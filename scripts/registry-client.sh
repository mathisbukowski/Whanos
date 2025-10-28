#!/bin/bash
# Whanos Docker Registry Client Helper Script
# This script helps interact with the Whanos Docker registry

set -e

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REGISTRY_HOST="${REGISTRY_HOST:-localhost:5000}"
REGISTRY_USER="${REGISTRY_USER:-whanos}"
REGISTRY_PASSWORD="${REGISTRY_PASSWORD:-}"

# Colors for output
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
NC='\033[0m' # No Color

function print_usage() {
    cat << EOF
Whanos Docker Registry Client Helper

Usage: $0 <command> [options]

Commands:
    login       Login to the Docker registry
    logout      Logout from the Docker registry
    list        List all images in the registry
    push        Push an image to the registry
    pull        Pull an image from the registry
    delete      Delete an image from the registry
    test        Test registry connectivity

Options:
    -r, --registry <host:port>    Registry host and port (default: ${REGISTRY_HOST})
    -u, --user <username>         Registry username (default: ${REGISTRY_USER})
    -p, --password <password>     Registry password
    -i, --image <image>           Image name (for push/pull/delete)
    -t, --tag <tag>               Image tag (default: latest)
    -h, --help                    Show this help message

Examples:
    # Login to registry
    $0 login -r localhost:5000 -u whanos -p mypassword

    # List all images
    $0 list -r localhost:5000 -u whanos -p mypassword

    # Push an image
    $0 push -r localhost:5000 -u whanos -p mypassword -i myapp -t v1.0

    # Pull an image
    $0 pull -r localhost:5000 -i myapp -t v1.0

    # Test connectivity
    $0 test -r localhost:5000 -u whanos -p mypassword

EOF
}

function log_info() {
    echo -e "${GREEN}[INFO]${NC} $1"
}

function log_warn() {
    echo -e "${YELLOW}[WARN]${NC} $1"
}

function log_error() {
    echo -e "${RED}[ERROR]${NC} $1" >&2
}

function registry_login() {
    log_info "Logging in to registry: ${REGISTRY_HOST}"

    if [ -z "${REGISTRY_PASSWORD}" ]; then
        log_error "Password is required for login"
        exit 1
    fi

    echo "${REGISTRY_PASSWORD}" | docker login "${REGISTRY_HOST}" -u "${REGISTRY_USER}" --password-stdin

    if [ $? -eq 0 ]; then
        log_info "Successfully logged in to ${REGISTRY_HOST}"
    else
        log_error "Failed to login to ${REGISTRY_HOST}"
        exit 1
    fi
}

function registry_logout() {
    log_info "Logging out from registry: ${REGISTRY_HOST}"
    docker logout "${REGISTRY_HOST}"
    log_info "Successfully logged out from ${REGISTRY_HOST}"
}

function registry_list() {
    log_info "Listing images in registry: ${REGISTRY_HOST}"

    if [ -z "${REGISTRY_PASSWORD}" ]; then
        log_error "Password is required to list images"
        exit 1
    fi

    # Get catalog from registry API
    RESPONSE=$(curl -s -u "${REGISTRY_USER}:${REGISTRY_PASSWORD}" "http://${REGISTRY_HOST}/v2/_catalog")

    if [ $? -eq 0 ]; then
        echo "${RESPONSE}" | python3 -m json.tool 2>/dev/null || echo "${RESPONSE}"
    else
        log_error "Failed to list images from ${REGISTRY_HOST}"
        exit 1
    fi
}

function registry_push() {
    local IMAGE="${IMAGE_NAME}"
    local TAG="${IMAGE_TAG:-latest}"

    if [ -z "${IMAGE}" ]; then
        log_error "Image name is required for push"
        exit 1
    fi

    local FULL_IMAGE="${REGISTRY_HOST}/${IMAGE}:${TAG}"

    log_info "Tagging image: ${IMAGE}:${TAG} as ${FULL_IMAGE}"
    docker tag "${IMAGE}:${TAG}" "${FULL_IMAGE}"

    log_info "Pushing image: ${FULL_IMAGE}"
    docker push "${FULL_IMAGE}"

    if [ $? -eq 0 ]; then
        log_info "Successfully pushed ${FULL_IMAGE}"
    else
        log_error "Failed to push ${FULL_IMAGE}"
        exit 1
    fi
}

function registry_pull() {
    local IMAGE="${IMAGE_NAME}"
    local TAG="${IMAGE_TAG:-latest}"

    if [ -z "${IMAGE}" ]; then
        log_error "Image name is required for pull"
        exit 1
    fi

    local FULL_IMAGE="${REGISTRY_HOST}/${IMAGE}:${TAG}"

    log_info "Pulling image: ${FULL_IMAGE}"
    docker pull "${FULL_IMAGE}"

    if [ $? -eq 0 ]; then
        log_info "Successfully pulled ${FULL_IMAGE}"
    else
        log_error "Failed to pull ${FULL_IMAGE}"
        exit 1
    fi
}

function registry_delete() {
    local IMAGE="${IMAGE_NAME}"
    local TAG="${IMAGE_TAG:-latest}"

    if [ -z "${IMAGE}" ]; then
        log_error "Image name is required for delete"
        exit 1
    fi

    if [ -z "${REGISTRY_PASSWORD}" ]; then
        log_error "Password is required to delete images"
        exit 1
    fi

    log_warn "Deleting image: ${IMAGE}:${TAG} from ${REGISTRY_HOST}"

    # Get the digest
    DIGEST=$(curl -s -u "${REGISTRY_USER}:${REGISTRY_PASSWORD}" \
        -H "Accept: application/vnd.docker.distribution.manifest.v2+json" \
        "http://${REGISTRY_HOST}/v2/${IMAGE}/manifests/${TAG}" \
        | grep -oP '"digest":\s*"\K[^"]+' | head -1)

    if [ -z "${DIGEST}" ]; then
        log_error "Failed to get digest for ${IMAGE}:${TAG}"
        exit 1
    fi

    log_info "Digest: ${DIGEST}"

    # Delete the manifest
    curl -X DELETE -u "${REGISTRY_USER}:${REGISTRY_PASSWORD}" \
        "http://${REGISTRY_HOST}/v2/${IMAGE}/manifests/${DIGEST}"

    if [ $? -eq 0 ]; then
        log_info "Successfully deleted ${IMAGE}:${TAG}"
        log_warn "Note: Run garbage collection on the registry to free up disk space"
    else
        log_error "Failed to delete ${IMAGE}:${TAG}"
        exit 1
    fi
}

function registry_test() {
    log_info "Testing registry connectivity: ${REGISTRY_HOST}"

    # Test without auth
    log_info "Testing unauthenticated access..."
    HTTP_CODE=$(curl -s -o /dev/null -w "%{http_code}" "http://${REGISTRY_HOST}/v2/")

    if [ "${HTTP_CODE}" -eq 200 ] || [ "${HTTP_CODE}" -eq 401 ]; then
        log_info "Registry is reachable (HTTP ${HTTP_CODE})"
    else
        log_error "Registry is not reachable (HTTP ${HTTP_CODE})"
        exit 1
    fi

    # Test with auth if password provided
    if [ -n "${REGISTRY_PASSWORD}" ]; then
        log_info "Testing authenticated access..."
        HTTP_CODE=$(curl -s -o /dev/null -w "%{http_code}" -u "${REGISTRY_USER}:${REGISTRY_PASSWORD}" "http://${REGISTRY_HOST}/v2/")

        if [ "${HTTP_CODE}" -eq 200 ]; then
            log_info "Authenticated access successful (HTTP ${HTTP_CODE})"
        else
            log_error "Authenticated access failed (HTTP ${HTTP_CODE})"
            exit 1
        fi
    fi

    log_info "Registry test completed successfully!"
}

# Parse command
COMMAND="${1:-}"
shift || true

if [ -z "${COMMAND}" ]; then
    print_usage
    exit 1
fi

# Parse options
while [[ $# -gt 0 ]]; do
    case $1 in
        -r|--registry)
            REGISTRY_HOST="$2"
            shift 2
            ;;
        -u|--user)
            REGISTRY_USER="$2"
            shift 2
            ;;
        -p|--password)
            REGISTRY_PASSWORD="$2"
            shift 2
            ;;
        -i|--image)
            IMAGE_NAME="$2"
            shift 2
            ;;
        -t|--tag)
            IMAGE_TAG="$2"
            shift 2
            ;;
        -h|--help)
            print_usage
            exit 0
            ;;
        *)
            log_error "Unknown option: $1"
            print_usage
            exit 1
            ;;
    esac
done

# Execute command
case "${COMMAND}" in
    login)
        registry_login
        ;;
    logout)
        registry_logout
        ;;
    list)
        registry_list
        ;;
    push)
        registry_push
        ;;
    pull)
        registry_pull
        ;;
    delete)
        registry_delete
        ;;
    test)
        registry_test
        ;;
    *)
        log_error "Unknown command: ${COMMAND}"
        print_usage
        exit 1
        ;;
esac

