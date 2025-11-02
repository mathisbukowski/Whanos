# Whanos

**Whanos** is a comprehensive CI/CD platform that automates the build, test, and deployment pipeline for multi-language applications using Jenkins, Docker, and Kubernetes.

## 🚀 Quick Start

```bash
# 1. Configure your infrastructure
cd ansible
cp inventory/hosts.yml.example inventory/hosts.yml
# Edit hosts.yml with your VPS IPs

# 2. Set up credentials
ansible-vault create group_vars/all.yml
# Add your credentials (see documentation)

# 3. Deploy the platform
ansible-playbook -i inventory/hosts.yml deploy.yml --ask-vault-pass

# 4. Access Jenkins
# Open http://YOUR_VPS1_IP:8080
# Login with your configured credentials
```

## 📋 Features

- ✅ **Multi-Language Support**: C, Java, JavaScript, Python, Befunge
- ✅ **Automated CI/CD**: Jenkins pipelines with Job DSL
- ✅ **Private Docker Registry**: Secure image storage on port 5000
- ✅ **Kubernetes Integration**: Automated deployment to K8s clusters
- ✅ **Infrastructure as Code**: Complete Ansible provisioning
- ✅ **Configuration as Code**: Jenkins configured via JCasC
- ✅ **Dynamic Job Creation**: Link Git repos automatically
- ✅ **Base Images**: Pre-built environments for each language

## 🏗️ Architecture

```
┌──────────────────┐
│  Jenkins + Registry  │  ◄─── VPS 1 (CI/CD)
│  Port 8080 & 5000 │
└──────────────────┘
         │
         │ Deploy
         ▼
┌──────────────────┐
│  K8s Master      │  ◄─── VPS 2 (Control Plane)
└──────────────────┘
         │
         ▼
┌──────────────────┐
│  K8s Workers     │  ◄─── VPS 3+ (App Runtime)
└──────────────────┘
```

## 📦 Components

### Jenkins Server
- **Port**: 8080
- **Purpose**: CI/CD orchestration
- **Features**: Job DSL, Pipeline, SCM polling
- **Plugins**: Git, Docker, Job DSL, JCasC

### Docker Registry
- **Port**: 5000
- **Purpose**: Private image storage
- **Content**: Base images & project builds

### Kubernetes Cluster
- **Namespace**: `whanos`
- **RBAC**: ServiceAccount with deployment permissions
- **Deployment**: Automated via Python helper script

## 📚 Documentation

Complete documentation available in [`docs/infrastructure.md`](docs/infrastructure.md):

- Installation & Deployment Guide
- Configuration Reference
- Troubleshooting Guide
- Development Guidelines
- Security Best Practices

## 🔧 Prerequisites

- **Ansible** 2.10+
- **Python** 3.8+
- **3+ VPS instances** (2 CPU, 4GB RAM each minimum)
- **SSH access** with root privileges

## 📁 Project Structure

```
whanos/
├── ansible/              # Infrastructure provisioning
│   ├── deploy.yml       # Main deployment playbook
│   ├── inventory/       # Server inventory
│   ├── roles/           # Ansible roles
│   │   ├── docker/
│   │   ├── docker-registry/
│   │   ├── jenkins/
│   │   └── kubernetes/
│   └── group_vars/      # Configuration variables
├── images/              # Base Docker images
│   ├── c/
│   ├── java/
│   ├── javascript/
│   ├── python/
│   └── befunge/
├── k8s/                 # Kubernetes manifests
│   ├── namespace.yml
│   └── rbac.yml
├── scripts/             # Utility scripts
│   └── deploy_from_whanos.py
└── docs/                # Documentation
    └── infrastructure.md
```

## 🎯 Usage

### Link a Project

1. Access Jenkins UI at `http://YOUR_VPS1_IP:8080`
2. Run the `link-project` job
3. Provide parameters:
   - **REPO_URL**: Your Git repository URL
   - **PROJECT_NAME**: Desired job name
   - **GIT_CREDENTIALS_ID**: (Optional) For private repos
4. New pipeline job created automatically

### Build Base Images

Navigate to `Whanos base images/` folder and run `Build all base images` job.

### Configure Project Deployment

Add `whanos.yml` to your repository root:

```yaml
deployment:
  replicas: 3
  ports:
    - 8080
  resources:
    requests:
      memory: "128Mi"
      cpu: "100m"
    limits:
      memory: "256Mi"
      cpu: "500m"
```

### Create Pipeline

Add `Jenkinsfile` to your repository:

```groovy
pipeline {
    agent any
    
    environment {
        REGISTRY = "${env.DOCKER_REGISTRY_HOST}:${env.DOCKER_REGISTRY_PORT}"
    }
    
    stages {
        stage('Build') {
            steps {
                sh 'docker build -t myapp:${BUILD_NUMBER} .'
            }
        }
        
        stage('Push') {
            steps {
                sh 'docker push ${REGISTRY}/myapp:${BUILD_NUMBER}'
            }
        }
        
        stage('Deploy') {
            steps {
                sh '''
                    python3 ${K8S_TEMPLATES}/../scripts/deploy_from_whanos.py \
                        --image ${REGISTRY}/myapp:${BUILD_NUMBER} \
                        --app myapp \
                        --namespace whanos \
                        --whanos-yml ./whanos.yml \
                        --apply
                '''
            }
        }
    }
}
```

## 🛠️ Supported Languages

| Language   | Base Image             | Compiler/Runtime  |
|-----------|------------------------|-------------------|
| C         | `whanos-c:latest`      | GCC, Make         |
| Java      | `whanos-java:latest`   | OpenJDK 17, Maven |
| JavaScript| `whanos-javascript:latest` | Node.js LTS   |
| Python    | `whanos-python:latest` | Python 3.10+      |
| Befunge   | `whanos-befunge:latest`| Custom Interpreter|

## 🔍 Troubleshooting

### Jenkins Jobs Not Appearing

```bash
# Check Job DSL plugin
ssh root@YOUR_VPS1_IP
ls /var/lib/jenkins/plugins | grep job-dsl

# Check Jenkins logs
sudo journalctl -u jenkins -n 100 | grep -i error

# Re-run Ansible deployment
cd ansible
ansible-playbook -i inventory/hosts.yml deploy.yml --ask-vault-pass
```

### Registry Connection Issues

```bash
# Test registry access
curl http://YOUR_VPS1_IP:5000/v2/_catalog

# Check Docker daemon config
cat /etc/docker/daemon.json

# Restart services
sudo systemctl restart docker
sudo systemctl restart whanos-registry
```

### Kubernetes Deployment Failures

```bash
# SSH to K8s master
ssh root@YOUR_VPS2_IP

# Check pods
kubectl get pods -n whanos
kubectl describe pod <pod-name> -n whanos
kubectl logs <pod-name> -n whanos
```

## 🔐 Security Notes

⚠️ **Important Security Considerations**:

- Change default Jenkins admin password immediately
- Docker Registry is configured as **insecure** (HTTP) by default
- For production: Enable TLS, add authentication, use private networks
- Use Ansible Vault for all sensitive data
- Implement firewall rules on all nodes
- Enable SSH key-based authentication only

## 📊 Monitoring

```bash
# Jenkins status
curl http://YOUR_VPS1_IP:8080/api/json

# Registry catalog
curl http://YOUR_VPS1_IP:5000/v2/_catalog

# Kubernetes resources
kubectl get all -n whanos
kubectl top nodes
kubectl top pods -n whanos
```

## 🔄 Maintenance

### Backup

```bash
# Jenkins
tar -czf jenkins-backup.tar.gz /var/lib/jenkins

# Registry
tar -czf registry-backup.tar.gz /var/lib/docker-registry

# Kubernetes
kubectl get all -n whanos -o yaml > whanos-backup.yaml
```

### Updates

```bash
# Update entire platform
cd ansible
ansible-playbook -i inventory/hosts.yml deploy.yml --ask-vault-pass

# Update only Jenkins
ansible-playbook -i inventory/hosts.yml deploy.yml --tags jenkins --ask-vault-pass
```

## 🤝 Contributing

Contributions are welcome! To add a new language:

1. Create `images/newlang/Dockerfile.base` and `Dockerfile.standalone`
2. Add language to `ansible/group_vars/jenkins_main.yml`
3. Redeploy with Ansible
4. Test base image build job in Jenkins

## 📖 Additional Resources

- [Complete Documentation](docs/infrastructure.md)
- [Jenkins Job DSL](https://github.com/jenkinsci/job-dsl-plugin/wiki)
- [Kubernetes Documentation](https://kubernetes.io/docs/)
- [Docker Registry](https://docs.docker.com/registry/)

## 📝 License

This project is provided as-is for educational purposes.

## 👥 Authors

DevOps Automation Project - Whanos Platform

---

**Version**: 1.0  
**Last Updated**: November 2, 2025

For detailed setup instructions, troubleshooting, and advanced configuration, see [`docs/infrastructure.md`](docs/infrastructure.md).
