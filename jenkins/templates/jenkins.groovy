
folder('Whanos') {
    displayName('Whanos')
    description('Whanos DevOps Platform - Main folder')
}
folder('Whanos/Images') {
    displayName('Whanos Base Images')
    description('Docker images build jobs')
}
folder('Whanos/Projects') {
    displayName('Projects')
    description('Linked project builds')
}
folder('Whanos/Utilities') {
    displayName('Utilities')
    description('System utility jobs')
}

def languages = ['c', 'java', 'javascript', 'python', 'befunge']

job('Whanos/Images/build-all-images') {
    displayName('Build All Base Images')
    description('Build all Whanos base and standalone images')

    steps {
        shell('''#!/bin/bash
set -e
echo "Building all Whanos images..."

LANGUAGES=(c java javascript python befunge)
REGISTRY="${DOCKER_REGISTRY_HOST:-localhost}:${DOCKER_REGISTRY_PORT:-5000}"
WHANOS_HOME="/var/lib/jenkins/whanos-images"

for LANG in "${LANGUAGES[@]}"; do
  echo "Building $LANG images..."
  docker build -t whanos-$LANG-base:latest -f ${WHANOS_HOME}/$LANG/Dockerfile.base ${WHANOS_HOME}/$LANG/
  docker tag whanos-$LANG-base:latest $REGISTRY/whanos-$LANG-base:latest
  docker push $REGISTRY/whanos-$LANG-base:latest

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
    job("Whanos/Images/build-${lang}-base") {
        displayName("Build ${lang.capitalize()} Base Image")
        description("Build ${lang} base image for Whanos platform")

        steps {
            shell("""#!/bin/bash
set -e
REGISTRY="\${DOCKER_REGISTRY_HOST:-localhost}:\${DOCKER_REGISTRY_PORT:-5000}"
WHANOS_HOME="/var/lib/jenkins/whanos-images"
docker build -t whanos-${lang}-base:latest -f \${WHANOS_HOME}/${lang}/Dockerfile.base \${WHANOS_HOME}/${lang}/
docker tag whanos-${lang}-base:latest \$REGISTRY/whanos-${lang}-base:latest
docker push \$REGISTRY/whanos-${lang}-base:latest
            """)
        }
    }

    job("Whanos/Images/build-${lang}-standalone") {
        displayName("Build ${lang.capitalize()} Standalone Image")
        description("Build ${lang} standalone image for Whanos platform")

        steps {
            shell("""#!/bin/bash
set -e
REGISTRY="\${DOCKER_REGISTRY_HOST:-localhost}:\${DOCKER_REGISTRY_PORT:-5000}"
WHANOS_HOME="/var/lib/jenkins/whanos-images"
docker build -t whanos-${lang}-standalone:latest -f \${WHANOS_HOME}/${lang}/Dockerfile.standalone \${WHANOS_HOME}/${lang}/
docker tag whanos-${lang}-standalone:latest \$REGISTRY/whanos-${lang}-standalone:latest
docker push \$REGISTRY/whanos-${lang}-standalone:latest
            """)
        }
    }
}

job('Whanos/link-project') {
    displayName('Link Project')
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
def projectName = "${PROJECT_NAME}"
def repoUrl = "${REPO_URL}"
def language = "${LANGUAGE}"
def enableK8s = ${ENABLE_K8S_DEPLOY}

pipelineJob("Whanos/Projects/${projectName}") {
  displayName("${projectName}")
  description("Whanos project: ${projectName} (${language})")
  
  properties {
    pipelineTriggers {
      triggers { scm('H/5 * * * *') }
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
            
            stage('Build Docker Image') {
              steps {
                script {
                  echo 'Building Docker image...'
                  sh '''
                    docker build -t \\${IMAGE_NAME}:\\${IMAGE_TAG} .
                    docker tag \\${IMAGE_NAME}:\\${IMAGE_TAG} \\${REGISTRY}/\\${IMAGE_NAME}:\\${IMAGE_TAG}
                  '''
                }
              }
            }
            
            stage('Push to Registry') {
              steps {
                script {
                  echo 'Pushing image to registry...'
                  sh 'docker push \\${REGISTRY}/\\${IMAGE_NAME}:\\${IMAGE_TAG}'
                }
              }
            }
            
            stage('Deploy to Kubernetes') {
              when {
                expression { ${enableK8s} && fileExists('whanos.yml') }
              }
              steps {
                script {
                  echo 'Deploying to Kubernetes...'
                  build job: 'Whanos/Utilities/deploy-to-kubernetes', parameters: [
                    string(name: 'APP_NAME', value: env.IMAGE_NAME),
                    string(name: 'IMAGE_TAG', value: env.IMAGE_TAG),
                    string(name: 'GIT_REPO', value: '${repoUrl}'),
                    string(name: 'GIT_BRANCH', value: 'main')
                  ]
                }
              }
            }
          }
          
          post {
            success {
              echo 'Pipeline completed successfully!'
            }
            failure {
              echo 'Pipeline failed!'
            }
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
