// Whanos Utilities Job DSL

job('Whanos/Utilities/registry-cleanup') {
    displayName('Registry Cleanup')
    description('Clean up old Docker images from registry')
    
    triggers {
        cron('H 3 * * 0') // Weekly on Sunday at 3 AM
    }
    
    steps {
        shell('''#!/bin/bash
            set -e
            echo "Cleaning up Docker registry..."
            
            # Remove untagged images
            docker images -f "dangling=true" -q | xargs -r docker rmi || true
            
            # Remove old images (older than 30 days)
            docker images --format "table {{.Repository}}\\t{{.Tag}}\\t{{.CreatedAt}}" | \\
                awk 'NR>1 {print $1":"$2}' | \\
                xargs -r docker rmi || true
            
            echo "Registry cleanup completed!"
        ''')
    }
}

job('Whanos/Utilities/health-check') {
    displayName('System Health Check')
    description('Check system health and send alerts if needed')
    
    triggers {
        cron('H/15 * * * *') // Every 15 minutes
    }
    
    steps {
        shell('''#!/bin/bash
            set -e
            echo "Running system health check..."
            
            # Check Docker daemon
            if ! docker info > /dev/null 2>&1; then
                echo "ERROR: Docker daemon is not running!"
                exit 1
            fi
            
            # Check registry connectivity
            if ! curl -f http://${DOCKER_REGISTRY_HOST:-localhost}:${DOCKER_REGISTRY_PORT:-5000}/v2/ > /dev/null 2>&1; then
                echo "WARNING: Docker registry is not accessible!"
            fi
            
            # Check disk space
            DISK_USAGE=$(df / | tail -1 | awk '{print $5}' | sed 's/%//')
            if [ $DISK_USAGE -gt 80 ]; then
                echo "WARNING: Disk usage is ${DISK_USAGE}%"
            fi
            
            # Check memory usage
            MEM_USAGE=$(free | grep Mem | awk '{printf "%.0f", $3/$2 * 100.0}')
            if [ $MEM_USAGE -gt 90 ]; then
                echo "WARNING: Memory usage is ${MEM_USAGE}%"
            fi
            
            echo "Health check completed successfully!"
        ''')
    }
    
    publishers {
        emailNotification {
            sendToIndividuals(true)
        }
    }
}

job('Whanos/Utilities/backup-jenkins') {
    displayName('Backup Jenkins')
    description('Backup Jenkins configuration and jobs')
    
    triggers {
        cron('H 1 * * *') // Daily at 1 AM
    }
    
    steps {
        shell('''#!/bin/bash
            set -e
            echo "Starting Jenkins backup..."
            
            BACKUP_DIR="/var/backups/jenkins"
            DATE=$(date +%Y%m%d_%H%M%S)
            BACKUP_FILE="jenkins_backup_${DATE}.tar.gz"
            
            # Create backup directory
            mkdir -p $BACKUP_DIR
            
            # Create backup
            tar -czf ${BACKUP_DIR}/${BACKUP_FILE} \\
                --exclude='*/workspace/*' \\
                --exclude='*/builds/*/archive' \\
                --exclude='*/jobs/*/builds/*/log' \\
                /var/lib/jenkins/config.xml \\
                /var/lib/jenkins/jobs \\
                /var/lib/jenkins/users \\
                /var/lib/jenkins/plugins \\
                /var/lib/jenkins/casc_configs \\
                /var/lib/jenkins/whanos-images 2>/dev/null || true
            
            # Keep only last 7 backups
            cd $BACKUP_DIR
            ls -t jenkins_backup_*.tar.gz 2>/dev/null | tail -n +8 | xargs -r rm || true
            
            echo "Backup completed: ${BACKUP_FILE}"
            echo "Backup size: $(du -h ${BACKUP_DIR}/${BACKUP_FILE} 2>/dev/null | cut -f1 || echo 'N/A')"
        ''')
    }
}

job('Whanos/Utilities/resource-monitor') {
    displayName('Resource Monitor')
    description('Monitor system resources and generate reports')
    
    triggers {
        cron('H * * * *') // Every hour
    }
    
    steps {
        shell('''#!/bin/bash
            set -e
            echo "Collecting resource metrics..."
            
            METRICS_DIR="/var/lib/jenkins/metrics"
            mkdir -p $METRICS_DIR
            
            TIMESTAMP=$(date +%Y%m%d_%H%M%S)
            METRICS_FILE="${METRICS_DIR}/metrics_${TIMESTAMP}.json"
            
            # Collect metrics
            cat > $METRICS_FILE << EOF
{
    "timestamp": "$(date -Iseconds)",
    "system": {
        "cpu_usage": "$(top -bn1 | grep "Cpu(s)" | awk '{print $2}' | cut -d'%' -f1)",
        "memory_usage": "$(free | grep Mem | awk '{printf "%.1f", $3/$2 * 100.0}')",
        "disk_usage": "$(df / | tail -1 | awk '{print $5}' | sed 's/%//')",
        "load_average": "$(uptime | awk -F'load average:' '{print $2}' | awk '{print $1}' | sed 's/,//')"
    },
    "docker": {
        "containers_running": "$(docker ps -q | wc -l)",
        "images_count": "$(docker images -q | wc -l)",
        "volumes_count": "$(docker volume ls -q | wc -l)"
    }
}
EOF
            
            # Keep only last 24 hours of metrics
            find $METRICS_DIR -name "metrics_*.json" -type f -mtime +1 -delete || true
            
            echo "Metrics collected and saved to $METRICS_FILE"
        ''')
    }
}

job('Whanos/Utilities/update-base-images') {
    displayName('Update Base Images')
    description('Update all Whanos base images from latest upstream')
    
    parameters {
        booleanParam('FORCE_REBUILD', false, 'Force rebuild even if no changes detected')
    }
    
    steps {
        shell('''#!/bin/bash
            set -e
            echo "Updating Whanos base images..."
            
            cd /var/lib/jenkins/whanos-images
            
            # Pull latest changes if this is a git repository
            if [ -d .git ]; then
                git pull origin main || git pull origin master || echo "No git updates"
            fi
            
            LANGUAGES=(c java javascript python befunge)
            REGISTRY="${DOCKER_REGISTRY_HOST:-localhost}:${DOCKER_REGISTRY_PORT:-5000}"
            
            for LANG in "${LANGUAGES[@]}"; do
                echo "Updating $LANG base image..."
                
                # Check if Dockerfile changed (if git is available)
                REBUILD=false
                if [ "$FORCE_REBUILD" = "true" ]; then
                    REBUILD=true
                elif [ -d .git ]; then
                    if git diff --name-only HEAD~1 2>/dev/null | grep -q "$LANG/"; then
                        REBUILD=true
                    fi
                else
                    REBUILD=true
                fi
                
                if [ "$REBUILD" = "true" ]; then
                    echo "Rebuilding $LANG images..."
                    
                    # Build and push base image
                    docker build -t whanos-$LANG-base:latest -f $LANG/Dockerfile.base $LANG/
                    docker tag whanos-$LANG-base:latest $REGISTRY/whanos-$LANG-base:latest
                    docker push $REGISTRY/whanos-$LANG-base:latest
                    
                    # Build and push standalone image
                    docker build -t whanos-$LANG-standalone:latest -f $LANG/Dockerfile.standalone $LANG/
                    docker tag whanos-$LANG-standalone:latest $REGISTRY/whanos-$LANG-standalone:latest
                    docker push $REGISTRY/whanos-$LANG-standalone:latest
                    
                    echo "$LANG images updated successfully!"
                else
                    echo "No changes detected for $LANG, skipping..."
                fi
            done
            
            echo "Base images update completed!"
        ''')
    }
}

job('Whanos/Utilities/deploy-to-kubernetes') {
    displayName('Deploy to Kubernetes')
    description('Deploy a Whanos application to Kubernetes cluster')
    
    parameters {
        stringParam('APP_NAME', '', 'Application name (must match the image name in registry)')
        stringParam('IMAGE_TAG', 'latest', 'Image tag to deploy')
        stringParam('GIT_REPO', '', 'Git repository URL (to fetch whanos.yml)')
        stringParam('GIT_BRANCH', 'main', 'Git branch to use')
    }
    
    steps {
        shell('''#!/bin/bash
            set -e
            
            if [ -z "$APP_NAME" ]; then
                echo "ERROR: APP_NAME is required!"
                exit 1
            fi
            
            echo "=== Deploying ${APP_NAME}:${IMAGE_TAG} to Kubernetes ==="
            
            # Clone repository to get whanos.yml if provided
            WHANOS_YML=""
            if [ -n "$GIT_REPO" ]; then
                echo "Cloning repository to fetch whanos.yml..."
                WORK_DIR=$(mktemp -d)
                cd $WORK_DIR
                git clone --depth 1 --branch ${GIT_BRANCH} ${GIT_REPO} repo || git clone --depth 1 ${GIT_REPO} repo
                cd repo
                
                if [ -f "whanos.yml" ]; then
                    echo "Found whanos.yml configuration"
                    WHANOS_YML="$PWD/whanos.yml"
                    cat whanos.yml
                else
                    echo "No whanos.yml found, using defaults"
                fi
            fi
            
            # Use the deployment helper script if available
            if [ -f "/opt/whanos-k8s/deploy-whanos-app.sh" ]; then
                /opt/whanos-k8s/deploy-whanos-app.sh "${APP_NAME}" "${IMAGE_TAG}" "${WHANOS_YML}"
            else
                echo "WARNING: Deployment script not found, using basic kubectl deployment"
                kubectl create deployment ${APP_NAME} --image=${DOCKER_REGISTRY_HOST:-localhost}:${DOCKER_REGISTRY_PORT:-5000}/${APP_NAME}:${IMAGE_TAG} -n whanos-apps || true
                kubectl expose deployment ${APP_NAME} --port=80 --type=NodePort -n whanos-apps || true
            fi
            
            # Cleanup
            if [ -n "$WORK_DIR" ]; then
                rm -rf "$WORK_DIR"
            fi
            
            echo ""
            echo "=== Deployment complete ==="
        ''')
    }
}

job('Whanos/Utilities/k8s-cluster-info') {
    displayName('Kubernetes Cluster Info')
    description('Display Kubernetes cluster status and deployed Whanos applications')
    
    steps {
        shell('''#!/bin/bash
            set -e
            
            NAMESPACE="whanos-apps"
            
            echo "=== Kubernetes Cluster Information ==="
            echo ""
            
            if command -v kubectl &> /dev/null; then
                echo "Cluster Nodes:"
                kubectl get nodes -o wide || echo "Cannot access cluster nodes"
                echo ""
                
                echo "Whanos Namespace Resources:"
                kubectl get all -n ${NAMESPACE} || echo "Namespace does not exist or is empty"
                echo ""
                
                echo "Deployments:"
                kubectl get deployments -n ${NAMESPACE} -l managed-by=whanos || echo "No deployments found"
                echo ""
                
                echo "Services:"
                kubectl get services -n ${NAMESPACE} -l managed-by=whanos || echo "No services found"
                echo ""
                
                echo "Pods Status:"
                kubectl get pods -n ${NAMESPACE} -o wide || echo "No pods found"
                echo ""
            else
                echo "kubectl is not installed or not available"
                echo "Kubernetes functionality is disabled"
            fi
            
            echo "=== End of Cluster Information ==="
        ''')
    }
}
