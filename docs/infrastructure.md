# Whanos - Complete Documentation

## Table of Contents

1. [Overview](#overview)
2. [Architecture](#architecture)
3. [Project Structure](#project-structure)
4. [Prerequisites](#prerequisites)
5. [Installation & Deployment](#installation--deployment)
6. [Components](#components)
7. [Supported Languages](#supported-languages)
8. [Configuration](#configuration)
9. [Usage](#usage)
10. [Troubleshooting](#troubleshooting)
11. [Development](#development)

---

## Overview

**Whanos** is an automated CI/CD platform that provides containerized build environments and Kubernetes deployment capabilities for multiple programming languages. It combines Jenkins for continuous integration, a private Docker registry for image storage, and Kubernetes for orchestration.

### Key Features

- **Multi-language Support**: C, Java, JavaScript, Python, and Befunge
- **Automated CI/CD Pipeline**: Build, test, and deploy applications automatically
- **Container-Based Builds**: Isolated build environments for each language
- **Kubernetes Integration**: Seamless deployment to Kubernetes clusters
- **Infrastructure as Code**: Complete Ansible-based provisioning
- **Private Docker Registry**: Secure image storage and distribution
- **Configuration as Code**: Jenkins configured via JCasC (Jenkins Configuration as Code)

---

## Architecture

Whanos uses a distributed architecture across multiple nodes:

```
┌─────────────────────────────────────────────────────────────────┐
│                          Whanos Platform                         │
├─────────────────────────────────────────────────────────────────┤
│                                                                   │
│  ┌──────────────────────────────────────────────────────────┐  │
│  │  VPS 1: Jenkins + Docker Registry                        │  │
│  │  ┌──────────────┐      ┌──────────────────────────────┐ │  │
│  │  │   Jenkins    │◄────►│   Docker Registry (port 5000)│ │  │
│  │  │  (port 8080) │      │   - Base Images Storage      │ │  │
│  │  │  - Job DSL   │      │   - Project Images Storage   │ │  │
│  │  │  - Build Jobs│      └──────────────────────────────┘ │  │
│  │  └──────────────┘                                        │  │
│  └──────────────────────────────────────────────────────────┘  │
│                              │                                   │
│                              │ Deploy                            │
│                              ▼                                   │
│  ┌──────────────────────────────────────────────────────────┐  │
│  │  Kubernetes Cluster                                      │  │
│  │  ┌────────────────────────────────────────────────────┐ │  │
│  │  │ VPS 2: K8s Master Node                             │ │  │
│  │  │  - API Server                                      │ │  │
│  │  │  - Scheduler                                       │ │  │
│  │  │  - Controller Manager                              │ │  │
│  │  └────────────────────────────────────────────────────┘ │  │
│  │  ┌────────────────────────────────────────────────────┐ │  │
│  │  │ VPS 3: K8s Worker Node(s)                          │ │  │
│  │  │  - Pod Execution                                   │ │  │
│  │  │  - Service Endpoints                               │ │  │
│  │  └────────────────────────────────────────────────────┘ │  │
│  └──────────────────────────────────────────────────────────┘  │
│                                                                   │
└─────────────────────────────────────────────────────────────────┘
```

### Infrastructure Components

1. **Jenkins Server (VPS 1)**
   - CI/CD orchestration
   - Job DSL for dynamic job creation
   - Pipeline execution
   - GitHub integration

2. **Docker Registry (VPS 1)**
   - Private image registry on port 5000
   - Stores base images for each language
   - Stores built application images

3. **Kubernetes Cluster (VPS 2 & 3)**
   - Master node (VPS 2): Control plane
   - Worker node(s) (VPS 3+): Application workload execution
   - Whanos namespace with RBAC configuration

---

## Project Structure

```
whanos/
├── ansible/                          # Infrastructure provisioning
│   ├── deploy.yml                   # Main deployment playbook
│   ├── prepare-vps.yml              # VPS preparation playbook
│   ├── registry-only.yml            # Registry-only deployment
│   ├── inventory/
│   │   └── hosts.yml                # Infrastructure inventory
│   ├── group_vars/                  # Ansible variables
│   │   ├── all.yml                  # Global variables (encrypted)
│   │   ├── jenkins_main.yml         # Jenkins configuration
│   │   ├── k8s_masters.yml          # K8s master config
│   │   ├── k8s_workers.yml          # K8s worker config
│   │   ├── registry_main.yml        # Registry configuration
│   │   └── whanos_main.yml          # Whanos main config
│   └── roles/                       # Ansible roles
│       ├── docker/                  # Docker installation
│       │   ├── handlers/main.yml
│       │   └── tasks/main.yml
│       ├── docker-registry/         # Private registry setup
│       │   ├── handlers/main.yml
│       │   ├── tasks/
│       │   │   ├── main.yml
│       │   │   ├── build_base_images.yml
│       │   │   └── systemd.yml
│       │   └── templates/
│       │       ├── config.yml.j2
│       │       ├── docker-compose.yml.j2
│       │       └── whanos-registry.service.j2
│       ├── jenkins/                 # Jenkins setup
│       │   ├── handlers/main.yml
│       │   ├── tasks/
│       │   │   ├── main.yml
│       │   │   └── install_plugins.yml
│       │   └── templates/
│       │       ├── jenkins-casc.yaml.j2    # JCasC configuration
│       │       └── whanos-config.groovy.j2  # Job DSL script
│       └── kubernetes/              # Kubernetes setup
│           ├── handlers/main.yml
│           └── tasks/main.yml
├── images/                          # Base Docker images
│   ├── befunge/
│   │   ├── Dockerfile.base         # Base image for runtime
│   │   └── Dockerfile.standalone   # Standalone build image
│   ├── c/
│   │   ├── Dockerfile.base
│   │   └── Dockerfile.standalone
│   ├── java/
│   │   ├── Dockerfile.base
│   │   └── Dockerfile.standalone
│   ├── javascript/
│   │   ├── Dockerfile.base
│   │   └── Dockerfile.standalone
│   └── python/
│       ├── Dockerfile.base
│       └── Dockerfile.standalone
├── k8s/                            # Kubernetes manifests
│   ├── namespace.yml               # Whanos namespace
│   └── rbac.yml                    # ServiceAccount & RBAC
├── scripts/                        # Utility scripts
│   ├── deploy_from_whanos.py      # K8s deployment helper
│   ├── deploy.sh                  # Deployment wrapper script
│   └── requirements.txt           # Python dependencies
└── docs/                          # Documentation
    └── infrastructure.md          # This file
```

---

## Prerequisites

### Required Software

- **Ansible** 2.10+ (on your control machine)
- **Python** 3.8+
- **SSH access** to all VPS instances
- **Root privileges** on all VPS instances

### Infrastructure Requirements

- **Minimum 3 VPS instances** (or servers):
  - VPS 1: Jenkins + Docker Registry (2 CPU, 4GB RAM minimum)
  - VPS 2: Kubernetes Master (2 CPU, 4GB RAM minimum)
  - VPS 3+: Kubernetes Worker(s) (2 CPU, 4GB RAM minimum)

### Network Requirements

- Open ports:
  - VPS 1: 8080 (Jenkins), 5000 (Docker Registry)
  - VPS 2: 6443 (K8s API), 2379-2380 (etcd), 10250-10252
  - VPS 3+: 10250 (kubelet), 30000-32767 (NodePort services)
- SSH access (port 22) to all nodes
- Connectivity between all nodes

---

## Installation & Deployment

### 1. Configure Inventory

Edit `ansible/inventory/hosts.yml` with your VPS IP addresses:

```yaml
all:
  vars:
    ansible_user: root
    ansible_python_interpreter: /usr/bin/python3
    ansible_ssh_private_key_file: ~/.ssh/id_rsa

  children:
    whanos_main:
      children:
        registry_main:
          children:
            jenkins_main:
              hosts:
                jenkins-registry:
                  ansible_host: "YOUR_VPS1_IP"
                  hostname: vps1

    kubernetes:
      children:
        k8s_masters:
          hosts:
            k8s-master:
              ansible_host: "YOUR_VPS2_IP"
              hostname: vps2

        k8s_workers:
          hosts:
            k8s-worker-1:
              ansible_host: "YOUR_VPS3_IP"
              hostname: vps3
```

### 2. Configure Variables

Create Ansible Vault encrypted file `ansible/group_vars/all.yml`:

```bash
cd ansible
ansible-vault create group_vars/all.yml
```

Add your credentials:

```yaml
vault_jenkins_admin_user: admin
vault_jenkins_admin_password: your_secure_password
vault_vps_host_1: YOUR_VPS1_IP
vault_vps_host_2: YOUR_VPS2_IP
vault_vps_host_3: YOUR_VPS3_IP
```

### 3. Deploy Infrastructure

```bash
# Full deployment (Jenkins + Registry + Kubernetes)
cd ansible
ansible-playbook -i inventory/hosts.yml deploy.yml --ask-vault-pass

# Optional: Prepare VPS (install basic packages)
ansible-playbook -i inventory/hosts.yml prepare-vps.yml --ask-vault-pass

# Optional: Deploy only registry
ansible-playbook -i inventory/hosts.yml registry-only.yml --ask-vault-pass
```

### 4. Verify Deployment

After deployment completes:

```bash
# Check Jenkins (from your local machine)
curl http://YOUR_VPS1_IP:8080

# Check Docker Registry
curl http://YOUR_VPS1_IP:5000/v2/_catalog

# Check Kubernetes
ssh root@YOUR_VPS2_IP
kubectl get nodes
kubectl get ns whanos
kubectl get sa -n whanos
```

### 5. Access Jenkins

1. Open browser: `http://YOUR_VPS1_IP:8080`
2. Login with credentials from `group_vars/all.yml`
3. Verify folders exist:
   - **Whanos base images** folder with language-specific jobs
   - **Projects** folder (empty initially)
   - **link-project** job

---

## Components

### 1. Jenkins Configuration

#### Installed Plugins

```yaml
jenkins_plugins:
  - configuration-as-code      # JCasC support
  - matrix-auth               # Matrix-based security
  - git                       # Git SCM
  - github                    # GitHub integration
  - job-dsl                   # Dynamic job creation
  - role-strategy             # Role-based authorization
  - docker-plugin             # Docker integration
  - docker-build-publish      # Docker build/push
  - ws-cleanup               # Workspace cleanup
  - parameterized-trigger    # Parameterized builds
  - conditional-buildstep    # Conditional build steps
```

#### Job Structure

**Whanos base images/** folder:
- `whanos-c` - Build C base image
- `whanos-java` - Build Java base image
- `whanos-javascript` - Build JavaScript base image
- `whanos-python` - Build Python base image
- `whanos-befunge` - Build Befunge base image
- `Build all base images` - Trigger all base image builds

**Projects/** folder:
- Dynamically created project jobs via `link-project`

**link-project** job:
- Parameters:
  - `REPO_URL`: Git repository URL
  - `PROJECT_NAME`: Name for the project
  - `GIT_CREDENTIALS_ID`: (Optional) Jenkins credentials ID
- Creates a Pipeline job in Projects/ folder
- Polls SCM every minute
- Looks for `Jenkinsfile` in repository root

#### Environment Variables

Set in Jenkins global properties:

```bash
DOCKER_REGISTRY_HOST=localhost
DOCKER_REGISTRY_PORT=5000
WHANOS_HOME=/var/lib/jenkins/whanos-images
K8S_TEMPLATES=/var/lib/jenkins/whanos-templates/k8s
```

### 2. Docker Registry

- **Port**: 5000
- **Storage**: Local filesystem
- **Configuration**: `/etc/docker/registry/config.yml`
- **Service**: systemd managed (`whanos-registry.service`)
- **Images stored**:
  - Base images: `localhost:5000/whanos-{language}:latest`
  - Project images: `localhost:5000/{project-name}:{tag}`

### 3. Kubernetes Cluster

#### Namespace

```yaml
apiVersion: v1
kind: Namespace
metadata:
  name: whanos
  labels:
    name: whanos
```

#### RBAC Configuration

- **ServiceAccount**: `whanos-deployer`
- **Role**: `whanos-deployer-role`
  - Permissions on pods, services, endpoints, events
  - Permissions on deployments, replicasets
- **RoleBinding**: `whanos-deployer-binding`

#### Deployment Helper

Python script at `scripts/deploy_from_whanos.py`:

```bash
# Generate manifests
python3 deploy_from_whanos.py \
  --image localhost:5000/myapp:v1 \
  --app myapp \
  --namespace whanos \
  --whanos-yml ./whanos.yml

# Apply to cluster
python3 deploy_from_whanos.py \
  --image localhost:5000/myapp:v1 \
  --app myapp \
  --namespace whanos \
  --whanos-yml ./whanos.yml \
  --apply
```

---

## Supported Languages

### C

**Base Image**: `whanos-c:latest`
- Based on Debian/Ubuntu
- Includes GCC, Make, and build essentials

**Dockerfile.base**:
```dockerfile
FROM debian:latest
RUN apt-get update && apt-get install -y gcc make libc-dev
```

**Dockerfile.standalone**:
- Multi-stage build
- Compiles and packages C application
- Minimal runtime image

### Java

**Base Image**: `whanos-java:latest`
- OpenJDK 17
- Maven or Gradle support

**Dockerfile.base**:
```dockerfile
FROM openjdk:17-jdk
RUN apt-get update && apt-get install -y maven
```

### JavaScript

**Base Image**: `whanos-javascript:latest`
- Node.js LTS
- npm included

**Dockerfile.base**:
```dockerfile
FROM node:lts
```

### Python

**Base Image**: `whanos-python:latest`
- Python 3.10+
- pip included

**Dockerfile.base**:
```dockerfile
FROM python:3.10
```

### Befunge

**Base Image**: `whanos-befunge:latest`
- Custom Befunge interpreter
- Specialized runtime environment

---

## Configuration

### Project Configuration File: `whanos.yml`

Place a `whanos.yml` file in your project repository root:

```yaml
deployment:
  replicas: 3
  ports:
    - 8080
    - 9090
  resources:
    requests:
      memory: "128Mi"
      cpu: "100m"
    limits:
      memory: "256Mi"
      cpu: "500m"
```

**Fields**:
- `deployment.replicas`: Number of pod replicas (default: 1)
- `deployment.ports`: List of container ports to expose
- `deployment.resources`: Kubernetes resource requests/limits
  - `requests`: Minimum guaranteed resources
  - `limits`: Maximum allowed resources

### Jenkinsfile

Your repository must contain a `Jenkinsfile` for pipeline execution:

```groovy
pipeline {
    agent any
    
    environment {
        REGISTRY = "${env.DOCKER_REGISTRY_HOST}:${env.DOCKER_REGISTRY_PORT}"
        IMAGE_NAME = "${env.PROJECT_NAME}"
        IMAGE_TAG = "${env.BUILD_NUMBER}"
    }
    
    stages {
        stage('Build') {
            steps {
                script {
                    // Build Docker image
                    sh """
                        docker build -t ${IMAGE_NAME}:${IMAGE_TAG} .
                        docker tag ${IMAGE_NAME}:${IMAGE_TAG} ${REGISTRY}/${IMAGE_NAME}:${IMAGE_TAG}
                        docker push ${REGISTRY}/${IMAGE_NAME}:${IMAGE_TAG}
                    """
                }
            }
        }
        
        stage('Deploy') {
            steps {
                script {
                    // Deploy to Kubernetes
                    sh """
                        python3 ${env.K8S_TEMPLATES}/../scripts/deploy_from_whanos.py \
                            --image ${REGISTRY}/${IMAGE_NAME}:${IMAGE_TAG} \
                            --app ${IMAGE_NAME} \
                            --namespace whanos \
                            --whanos-yml ./whanos.yml \
                            --apply
                    """
                }
            }
        }
    }
}
```

---

## Usage

### Linking a Project

1. **Via Jenkins UI**:
   - Navigate to Jenkins
   - Click on `link-project` job
   - Click "Build with Parameters"
   - Fill in:
     - `REPO_URL`: Your Git repository URL
     - `PROJECT_NAME`: Desired project name
     - `GIT_CREDENTIALS_ID`: (Optional) Credentials for private repos
   - Click "Build"

2. **Expected Result**:
   - New pipeline job created in `Projects/` folder
   - Job name: `PROJECT_NAME`
   - Job polls repository every minute
   - Triggers build on code changes

### Building Base Images

1. Navigate to `Whanos base images/` folder
2. Click `Build all base images` job
3. Click "Build Now"
4. All language base images will be built and pushed to registry

### Project Build & Deploy Flow

1. **Developer pushes code** to linked repository
2. **Jenkins detects change** (SCM polling every minute)
3. **Pipeline executes**:
   - Checkout code
   - Build Docker image using appropriate base image
   - Tag and push to private registry
   - Generate Kubernetes manifests from `whanos.yml`
   - Deploy to Kubernetes cluster
4. **Application runs** on Kubernetes worker nodes

### Accessing Deployed Applications

Services are exposed via NodePort (default: 30000-32767):

```bash
# Get service details
kubectl get svc -n whanos

# Example output:
# NAME         TYPE       CLUSTER-IP      EXTERNAL-IP   PORT(S)          AGE
# myapp-svc    NodePort   10.96.100.200   <none>        8080:31234/TCP   5m

# Access application
curl http://WORKER_NODE_IP:31234
```

---

## Troubleshooting

### Jenkins Jobs Not Created

**Symptom**: Folders and jobs don't appear after deployment

**Possible Causes**:
1. Job DSL plugin not installed
2. JCasC configuration not applied
3. Script execution failed

**Solutions**:

```bash
# SSH to Jenkins server
ssh root@YOUR_VPS1_IP

# Check Jenkins logs
sudo journalctl -u jenkins -n 200 --no-pager | grep -i "job-dsl\|casc\|error"

# Check if Job DSL plugin exists
ls /var/lib/jenkins/plugins | grep job-dsl

# Verify JCasC configuration
sudo -u jenkins cat /var/lib/jenkins/casc_configs/jenkins.yaml

# Verify Job DSL script exists
sudo -u jenkins cat /var/lib/jenkins/whanos-templates/jenkins.groovy

# Manual execution via Script Console (Jenkins UI)
# Navigate to: Manage Jenkins > Script Console
# Paste and run the groovy script content
```

**Fix**: Re-run Ansible playbook ensuring plugins install successfully:

```bash
cd ansible
ansible-playbook -i inventory/hosts.yml deploy.yml --ask-vault-pass --tags jenkins
```

### Docker Registry Connection Issues

**Symptom**: Cannot push/pull images from registry

**Solutions**:

```bash
# Check registry is running
curl http://YOUR_VPS1_IP:5000/v2/_catalog

# Check Docker daemon configuration
ssh root@YOUR_VPS1_IP
cat /etc/docker/daemon.json

# Should contain:
# {
#   "insecure-registries": ["YOUR_VPS1_IP:5000", "localhost:5000"]
# }

# Restart Docker if needed
sudo systemctl restart docker
sudo systemctl restart whanos-registry

# Test push manually
docker tag alpine:latest YOUR_VPS1_IP:5000/test:latest
docker push YOUR_VPS1_IP:5000/test:latest
```

### Kubernetes Deployment Failures

**Symptom**: Pods not starting or CrashLoopBackOff

**Solutions**:

```bash
# SSH to K8s master
ssh root@YOUR_VPS2_IP

# Check pod status
kubectl get pods -n whanos
kubectl describe pod <pod-name> -n whanos
kubectl logs <pod-name> -n whanos

# Check if image is accessible
kubectl run test --image=YOUR_VPS1_IP:5000/myapp:v1 --dry-run=client -o yaml

# Verify RBAC
kubectl get sa -n whanos
kubectl get role -n whanos
kubectl get rolebinding -n whanos

# Check deployment
kubectl get deployment -n whanos
kubectl describe deployment <deployment-name> -n whanos
```

### Plugin Installation Failures

**Symptom**: Jenkins plugins not installing during Ansible run

**Solutions**:

```bash
# Check plugin installation output in Ansible
# Look for errors in task: "Install Jenkins plugins using plugin manager"

# Manual plugin installation
ssh root@YOUR_VPS1_IP
cd /tmp
wget https://github.com/jenkinsci/plugin-installation-manager-tool/releases/download/2.12.13/jenkins-plugin-manager-2.12.13.jar

# Create plugin list
cat > /tmp/plugins.txt << EOF
configuration-as-code
job-dsl
git
github
docker-plugin
EOF

# Install plugins
java -jar jenkins-plugin-manager.jar \
  --war /usr/share/java/jenkins.war \
  --plugin-download-directory /var/lib/jenkins/plugins \
  --plugin-file /tmp/plugins.txt

# Fix permissions
chown -R jenkins:jenkins /var/lib/jenkins/plugins

# Restart Jenkins
sudo systemctl restart jenkins
```

### Network Connectivity Issues

**Symptom**: Nodes cannot communicate

**Solutions**:

```bash
# Test connectivity from Jenkins to Registry
ssh root@YOUR_VPS1_IP
curl http://localhost:5000/v2/_catalog

# Test connectivity from Jenkins to K8s
ssh root@YOUR_VPS1_IP
curl -k https://YOUR_VPS2_IP:6443

# Test connectivity from K8s to Registry
ssh root@YOUR_VPS2_IP
curl http://YOUR_VPS1_IP:5000/v2/_catalog

# Check firewall rules
sudo iptables -L -n
sudo ufw status

# Ensure required ports are open
sudo ufw allow 8080/tcp    # Jenkins
sudo ufw allow 5000/tcp    # Registry
sudo ufw allow 6443/tcp    # K8s API
```

---

## Development

### Adding a New Language

1. **Create Dockerfiles**:

```bash
mkdir images/newlang
cd images/newlang

# Create Dockerfile.base
cat > Dockerfile.base << 'EOF'
FROM debian:latest
RUN apt-get update && apt-get install -y newlang-compiler
EOF

# Create Dockerfile.standalone
cat > Dockerfile.standalone << 'EOF'
FROM localhost:5000/whanos-newlang:latest
COPY . /app
WORKDIR /app
RUN compile-command
CMD ["./app"]
EOF
```

2. **Update Jenkins Configuration**:

Edit `ansible/group_vars/jenkins_main.yml`:

```yaml
supported_languages:
  - c
  - java
  - javascript
  - python
  - befunge
  - newlang  # Add your language
```

3. **Redeploy**:

```bash
cd ansible
ansible-playbook -i inventory/hosts.yml deploy.yml --ask-vault-pass
```

### Custom Job Templates

Edit `ansible/roles/jenkins/templates/whanos-config.groovy.j2`:

```groovy
// Add custom job
job('custom-job') {
    displayName('Custom Job')
    description('My custom job')
    
    steps {
        shell('''
            #!/bin/bash
            echo "Custom job execution"
        ''')
    }
}
```

### Modifying Deployment Script

Edit `scripts/deploy_from_whanos.py` to customize:
- Resource defaults
- Service type (NodePort, LoadBalancer, ClusterIP)
- Additional Kubernetes resources (Ingress, ConfigMap, etc.)

### Testing Changes Locally

```bash
# Test Ansible playbook syntax
cd ansible
ansible-playbook -i inventory/hosts.yml deploy.yml --syntax-check

# Test with --check mode (dry run)
ansible-playbook -i inventory/hosts.yml deploy.yml --check --ask-vault-pass

# Test specific role
ansible-playbook -i inventory/hosts.yml deploy.yml --tags jenkins --ask-vault-pass

# Test Python deployment script
cd scripts
python3 deploy_from_whanos.py --help
python3 -m pytest test_deploy.py  # If tests exist
```

---

## Security Considerations

### Jenkins Security

- Change default admin password immediately
- Use credentials manager for sensitive data
- Enable CSRF protection (default in JCasC)
- Restrict job permissions using Matrix Authorization
- Keep Jenkins and plugins updated

### Docker Registry Security

- Currently configured as insecure registry (HTTP)
- For production: Configure TLS certificates
- Implement authentication (htpasswd, token)
- Use registry proxy/cache for external images

### Kubernetes Security

- RBAC configured with minimal permissions
- Use NetworkPolicies to restrict pod communication
- Enable Pod Security Policies/Standards
- Rotate service account tokens regularly
- Use secrets for sensitive data

### Network Security

- Use VPN or private network between nodes
- Configure firewall rules (iptables/ufw)
- Implement SSH key-based authentication only
- Disable root SSH login (use sudo)
- Enable fail2ban for SSH protection

---

## Maintenance

### Backup Procedures

```bash
# Jenkins backup
ssh root@YOUR_VPS1_IP
tar -czf jenkins-backup-$(date +%Y%m%d).tar.gz \
  /var/lib/jenkins/jobs \
  /var/lib/jenkins/users \
  /var/lib/jenkins/casc_configs

# Registry backup
tar -czf registry-backup-$(date +%Y%m%d).tar.gz \
  /var/lib/docker-registry

# Kubernetes backup (on master)
ssh root@YOUR_VPS2_IP
kubectl get all -n whanos -o yaml > whanos-backup-$(date +%Y%m%d).yaml
```

### Update Procedures

```bash
# Update Jenkins plugins
# Via UI: Manage Jenkins > Manage Plugins > Updates

# Update base images
# Rebuild all base images via Jenkins job

# Update Kubernetes components
ssh root@YOUR_VPS2_IP
sudo apt update
sudo apt upgrade kubeadm kubelet kubectl

# Re-run Ansible playbook for full update
cd ansible
ansible-playbook -i inventory/hosts.yml deploy.yml --ask-vault-pass
```

### Monitoring

```bash
# Jenkins monitoring
curl http://YOUR_VPS1_IP:8080/metrics/currentUser/metrics

# Docker Registry monitoring
curl http://YOUR_VPS1_IP:5000/metrics

# Kubernetes monitoring
kubectl top nodes
kubectl top pods -n whanos

# System monitoring (on each node)
htop
df -h
free -h
```

---

## References

- [Jenkins Documentation](https://www.jenkins.io/doc/)
- [Jenkins Configuration as Code](https://github.com/jenkinsci/configuration-as-code-plugin)
- [Job DSL Plugin](https://github.com/jenkinsci/job-dsl-plugin/wiki)
- [Docker Registry](https://docs.docker.com/registry/)
- [Kubernetes Documentation](https://kubernetes.io/docs/)
- [Ansible Documentation](https://docs.ansible.com/)

---

## License

This project is provided as-is for educational purposes.

---

## Contributors

Whanos Platform - DevOps Automation Project

---

**Last Updated**: November 2, 2025