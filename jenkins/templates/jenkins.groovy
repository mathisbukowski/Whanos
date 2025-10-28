folder('Whanos base images') {
    displayName('Whanos base images')
    description('Whanos base images build jobs')
}
folder('Projects') {
    displayName('Projects')
    description('Linked project builds')
}

folder('Utilities') {
    displayName('Utilities')
    description('System utility jobs')
}

def languages = ['c', 'java', 'javascript', 'python', 'befunge']

job('Whanos base images/Build all base images') {
    displayName('Build all base images')
    description('Build all Whanos base images and push to registry')

    steps {
        shell('''#!/bin/bash
set -e
echo "Building all Whanos images..."

LANGUAGES=(c java javascript python befunge)
REGISTRY="${DOCKER_REGISTRY_HOST:-localhost}:${DOCKER_REGISTRY_PORT:-5000}"
WHANOS_HOME="/var/lib/jenkins/whanos-images"

docker login "$REGISTRY" -u "${DOCKER_REGISTRY_USER:-$JENKINS_USERNAME}" -p "${DOCKER_REGISTRY_PASSWORD:-$JENKINS_ADMIN_PASSWORD}" || true

for LANG in "${LANGUAGES[@]}"; do
  echo "Building $LANG base image..."
  docker build -t whanos-$LANG:latest -f ${WHANOS_HOME}/$LANG/Dockerfile.base ${WHANOS_HOME}/$LANG/
  docker tag whanos-$LANG:latest $REGISTRY/whanos-$LANG:latest
  docker push $REGISTRY/whanos-$LANG:latest
  echo "✓ $LANG base image pushed"

  docker build -t whanos-$LANG-standalone:latest -f ${WHANOS_HOME}/$LANG/Dockerfile.standalone ${WHANOS_HOME}/$LANG/
  docker tag whanos-$LANG-standalone:latest $REGISTRY/whanos-$LANG-standalone:latest
  docker push $REGISTRY/whanos-$LANG-standalone:latest
done

echo "All images built successfully!"
        ''')
    }

    triggers {
        cron('H 2 * * *') // Daily at 2 AM
    }
}

languages.each { lang ->
    job("Whanos base images/whanos-${lang}") {
        displayName("whanos-${lang}")
        description("Build ${lang} base image for Whanos platform")

        steps {
            shell("""#!/bin/bash
set -e
REGISTRY=\"\${DOCKER_REGISTRY_HOST:-localhost}:\${DOCKER_REGISTRY_PORT:-5000}\"
WHANOS_HOME="/var/lib/jenkins/whanos-images"

docker login "$REGISTRY" -u "${DOCKER_REGISTRY_USER:-$JENKINS_USERNAME}" -p "${DOCKER_REGISTRY_PASSWORD:-$JENKINS_ADMIN_PASSWORD}" || true

docker build -t whanos-${lang}:latest -f \${WHANOS_HOME}/${lang}/Dockerfile.base \${WHANOS_HOME}/${lang}/
docker tag whanos-${lang}:latest $REGISTRY/whanos-${lang}:latest
docker push $REGISTRY/whanos-${lang}:latest
            """)
        }
    }
}

job('link-project') {
    displayName('link-project')
    description('Link a Git repository to Whanos for automatic CI/CD')

    parameters {
        stringParam('REPO_URL', '', 'Git repository URL to link')
        stringParam('PROJECT_NAME', '', 'Project name (will be used as job name)')
        choiceParam('LANGUAGE', languages, 'Programming language of the project')
        booleanParam('ENABLE_K8S_DEPLOY', false, 'Enable automatic Kubernetes deployment (requires whanos.yml)')
    }

    steps {
        dsl {
            text('''
import groovy.json.JsonSlurper

def projectName = "${PROJECT_NAME}"
if (!projectName?.trim()) {
  projectName = new URL("${REPO_URL}").path.tokenize('/')[-1].replaceAll(/\.git$/, '')
}
def repoUrl = "${REPO_URL}"

def detectLanguageScript = '''#!/bin/bash
set -e
if [ -f Makefile ]; then echo c; exit 0; fi
if [ -d app ] && [ -f app/pom.xml ]; then echo java; exit 0; fi
if [ -f package.json ]; then echo javascript; exit 0; fi
if [ -f requirements.txt ]; then echo python; exit 0; fi
if [ -d app ] && [ -f app/main.bf ] && [ ! -f package.json ] && [ ! -f requirements.txt ]; then echo befunge; exit 0; fi
echo unknown; exit 0
'''

pipelineJob("Projects/${projectName}") {
  displayName("${projectName}")
  description("Whanos project: ${projectName}")
  properties {
    pipelineTriggers {
      triggers { scm('H/1 * * * *') }
    }
  }

  definition {
    cps {
      script("""
        pipeline {
          agent any

          environment {
            REGISTRY = "${DOCKER_REGISTRY_HOST:-localhost}:${DOCKER_REGISTRY_PORT:-5000}"
            IMAGE_NAME = '${projectName}'
            IMAGE_TAG = 'latest'
          }

          stages {
            stage('Checkout') {
              steps {
                git url: '${repoUrl}', branch: 'main'
              }
            }
            stage('Detect language') {
              steps {
                script {
                  sh 'echo Detecting language...'
                  env.LANG_DETECTED = sh(returnStdout: true, script: '''${detectLanguageScript}''').trim()
                  echo "Detected language: ${env.LANG_DETECTED}"
                  if (env.LANG_DETECTED == 'unknown') {
                    error 'Unsupported or non Whanos-compatible repository layout.'
                  }
                }
              }
            }
            stage('Build image') {
              steps {
                script {
                  def hasDockerfile = fileExists('Dockerfile')
                  def baseOrStandalone = hasDockerfile ? 'base' : 'standalone'
                  def baseImage = "$REGISTRY/whanos-${env.LANG_DETECTED}:latest"
                  sh """
                    echo Using base image: ${baseImage}
                    if [ ! -f Dockerfile ]; then
                      echo 'No Dockerfile detected, using standalone build path'
                    fi
                  """
                  if (!hasDockerfile) {
                    sh """
                      # Build user app image from Whanos standalone image by sending repo context
                      docker build --pull -t ${IMAGE_NAME}:${IMAGE_TAG} -f /var/lib/jenkins/whanos-images/${env.LANG_DETECTED}/Dockerfile.standalone .
                    """
                  } else {
                    sh """
                      # Ensure FROM points to whanos base image in user Dockerfile
                      if ! grep -qi "^from.*whanos-${env.LANG_DETECTED}" Dockerfile; then
                        echo 'WARNING: Dockerfile does not start with a Whanos base image'
                      fi
                      docker build --pull -t ${IMAGE_NAME}:${IMAGE_TAG} .
                    """
                  }
                  sh '''
                    docker tag ${IMAGE_NAME}:${IMAGE_TAG} ${REGISTRY}/${IMAGE_NAME}:${IMAGE_TAG}
                    echo Pushing to ${REGISTRY}/${IMAGE_NAME}:${IMAGE_TAG}
                    docker login "$REGISTRY" -u "${DOCKER_REGISTRY_USER:-$JENKINS_USERNAME}" -p "${DOCKER_REGISTRY_PASSWORD:-$JENKINS_ADMIN_PASSWORD}" || true
                    docker push ${REGISTRY}/${IMAGE_NAME}:${IMAGE_TAG}
                  '''
                }
              }
            }
            stage('Deploy (if whanos.yml)') {
              when { expression { fileExists('whanos.yml') } }
              steps {
                script {
                  sh '''
                    /var/lib/jenkins/whanos-templates/deploy.sh ${REGISTRY}/${IMAGE_NAME}:${IMAGE_TAG} ${IMAGE_NAME} whanos ./whanos.yml
                  '''
                }
              }
            }
          }

          post {
            success { echo 'Pipeline completed successfully!' }
            failure { echo 'Pipeline failed!' }
          }
        }
      """.stripIndent())
      sandbox(true)
    }
  }
}
            ''')
            removeAction('DELETE')
        }
    }
}
