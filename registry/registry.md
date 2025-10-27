# Whanos Docker Registry

## Overview

The Whanos Docker Registry is a private Docker registry that stores all containerized applications built by the Whanos infrastructure. It includes a web UI for easy image management and is integrated with Jenkins for automated image pushing and Kubernetes for deployment.

## Architecture

- **Registry Service**: Official Docker Registry v2 on port 5000
- **Web UI**: Docker Registry UI on port 5001 for image browsing
- **Authentication**: htpasswd-based authentication
- **Storage**: Persistent volume for image data
- **Network**: Dedicated Docker network for service communication

## Quick Start

### Prerequisites

- Docker and Docker Compose installed
- `htpasswd` utility (from apache2-utils/httpd-tools package)

### Start the Registry

```bash
cd Whanos

./scripts/setup-registry.sh start

./scripts/setup-registry.sh start -u admin -p mypassword
