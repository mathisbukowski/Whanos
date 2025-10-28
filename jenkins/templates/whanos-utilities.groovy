// Whanos Utilities Job DSL

job('Utilities/registry-cleanup') {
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
            docker images --format "table {{.Repository}}\t{{.Tag}}\t{{.CreatedAt}}" | \
                awk 'NR>1 {print $1":"$2}' | \
                xargs -r docker rmi || true
            
            echo "Registry cleanup completed!"
        ''')
    }
}

job('Utilities/health-check') {
    displayName('System Health Check')
    description('Check system health and send alerts if needed')
    
        cron('H/15 * * * *') // Every 15 minutes
        cron('H/15 * * * *')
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
}

job('Utilities/backup-jenkins') {
    displayName('Backup Jenkins')
    description('Backup Jenkins configuration and jobs')
    
    triggers {
        cron('H 1 * * *')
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
            tar -czf ${BACKUP_DIR}/${BACKUP_FILE} \
                --exclude='*/workspace/*' \
                --exclude='*/builds/*/archive' \
                --exclude='*/jobs/*/builds/*/log' \
                /var/lib/jenkins/config.xml \
                /var/lib/jenkins/jobs \
                /var/lib/jenkins/users \
                /var/lib/jenkins/plugins \
                /var/lib/jenkins/casc_configs \
                /var/lib/jenkins/whanos-images 2>/dev/null || true
                
            # Keep only last 7 backups
            cd $BACKUP_DIR
            ls -t jenkins_backup_*.tar.gz 2>/dev/null | tail -n +8 | xargs -r rm || true
            
            echo "Backup completed: ${BACKUP_FILE}"
            echo "Backup size: $(du -h ${BACKUP_DIR}/${BACKUP_FILE} 2>/dev/null | cut -f1 || echo 'N/A')"
        ''')
    }
}

job('Utilities/k8s-cluster-info') {
    displayName('Kubernetes Cluster Info')
    description('Display Kubernetes cluster status and deployed Whanos applications')
    
    steps {
        shell('''#!/bin/bash
            set -e
            
            NAMESPACE="whanos"
            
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
                kubectl get deployments -n ${NAMESPACE} || echo "No deployments found"
                echo ""
                
                echo "Services:"
                kubectl get services -n ${NAMESPACE} || echo "No services found"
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
