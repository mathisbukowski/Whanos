#!/bin/bash

RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m'

REGISTRY_URL="localhost:5000"
REGISTRY_USER="whanos"
REGISTRY_PASSWORD=""

print_status() {
    echo -e "${BLUE}[INFO]${NC} $1"
}

print_success() {
    echo -e "${GREEN}[SUCCESS]${NC} $1"
}

print_error() {
    echo -e "${RED}[ERROR]${NC} $1"
}

print_warning() {
    echo -e "${YELLOW}[WARNING]${NC} $1"
}

registry_login() {
    if [ -z "$REGISTRY_PASSWORD" ]; then
        read -s -p "Enter registry password: " REGISTRY_PASSWORD
        echo
    fi

    print_status "Logging in to registry $REGISTRY_URL..."
    echo "$REGISTRY_PASSWORD" | docker login -u "$REGISTRY_USER" --password-stdin "$REGISTRY_URL"

    if [ $? -eq 0 ]; then
        print_success "Successfully logged in to registry"
    else
        print_error "Failed to login to registry"
        exit 1
    fi
}

registry_logout() {
    print_status "Logging out from registry $REGISTRY_URL..."
    docker logout "$REGISTRY_URL"
    print_success "Successfully logged out from registry"
}

push_image() {
    local image_name="$1"
    local tag="${2:-latest}"

    if [ -z "$image_name" ]; then
        print_error "Image name is required"
        exit 1
    fi

    local full_image_name="$REGISTRY_URL/$image_name:$tag"

    print_status "Tagging image $image_name:$tag as $full_image_name..."
    docker tag "$image_name:$tag" "$full_image_name"

    if [ $? -eq 0 ]; then
        print_status "Pushing image $full_image_name to registry..."
        docker push "$full_image_name"

        if [ $? -eq 0 ]; then
            print_success "Successfully pushed image $full_image_name"
        else
            print_error "Failed to push image $full_image_name"
            exit 1
        fi
    else
        print_error "Failed to tag image"
        exit 1
    fi
}

pull_image() {
    local image_name="$1"
    local tag="${2:-latest}"

    if [ -z "$image_name" ]; then
        print_error "Image name is required"
        exit 1
    fi

    local full_image_name="$REGISTRY_URL/$image_name:$tag"

    print_status "Pulling image $full_image_name from registry..."
    docker pull "$full_image_name"

    if [ $? -eq 0 ]; then
        print_success "Successfully pulled image $full_image_name"
    else
        print_error "Failed to pull image $full_image_name"
        exit 1
    fi
}

list_images() {
    print_status "Listing images in registry $REGISTRY_URL..."

    if command -v curl &> /dev/null; then
        local auth_header=""
        if [ -n "$REGISTRY_USER" ] && [ -n "$REGISTRY_PASSWORD" ]; then
            auth_header="-u $REGISTRY_USER:$REGISTRY_PASSWORD"
        fi

        local response=$(curl -s $auth_header "http://$REGISTRY_URL/v2/_catalog")
        echo "$response" | python3 -m json.tool 2>/dev/null || echo "$response"
    else
        print_warning "curl not found. Please install curl to list images via API"
        print_status "Alternatively, check the registry UI at http://localhost:5001"
    fi
}

build_and_push_base_images() {
    local languages=("c" "java" "javascript" "python" "befunge")
    local project_root="$(dirname "$0")/.."

    print_status "Building and pushing all Whanos base images..."

    for lang in "${languages[@]}"; do
        print_status "Building whanos-$lang base image..."

        if [ -f "$project_root/images/$lang/Dockerfile.base" ]; then
            docker build -t "whanos-$lang" -f "$project_root/images/$lang/Dockerfile.base" "$project_root/images/$lang"

            if [ $? -eq 0 ]; then
                print_success "Successfully built whanos-$lang"
                push_image "whanos-$lang" "latest"
            else
                print_error "Failed to build whanos-$lang"
            fi
        else
            print_warning "Dockerfile.base not found for $lang"
        fi
    done
}

show_help() {
    echo "Usage: $0 [COMMAND] [OPTIONS]"
    echo ""
    echo "Commands:"
    echo "  login                    Login to the registry"
    echo "  logout                   Logout from the registry"
    echo "  push IMAGE [TAG]         Push an image to the registry"
    echo "  pull IMAGE [TAG]         Pull an image from the registry"
    echo "  list                     List images in the registry"
    echo "  build-base-images        Build and push all Whanos base images"
    echo "  help                     Show this help message"
    echo ""
    echo "Options:"
    echo "  -r, --registry URL       Registry URL (default: localhost:5000)"
    echo "  -u, --user USERNAME      Registry username (default: whanos)"
    echo "  -p, --password PASSWORD  Registry password (will prompt if not provided)"
    echo ""
    echo "Examples:"
    echo "  $0 login                                    # Login to registry"
    echo "  $0 push my-app latest                       # Push my-app:latest"
    echo "  $0 pull whanos-java                         # Pull whanos-java:latest"
    echo "  $0 list                                     # List all images"
    echo "  $0 build-base-images                        # Build and push all base images"
}

COMMAND=""
IMAGE_NAME=""
IMAGE_TAG=""

while [[ $# -gt 0 ]]; do
    case $1 in
        login|logout|list|build-base-images|help)
            COMMAND="$1"
            shift
            ;;
        push|pull)
            COMMAND="$1"
            IMAGE_NAME="$2"
            IMAGE_TAG="$3"
            shift 3
            ;;
        -r|--registry)
            REGISTRY_URL="$2"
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
        *)
            if [ -z "$COMMAND" ]; then
                COMMAND="$1"
                shift
            elif [ -z "$IMAGE_NAME" ]; then
                IMAGE_NAME="$1"
                shift
            elif [ -z "$IMAGE_TAG" ]; then
                IMAGE_TAG="$1"
                shift
            else
                print_error "Unknown option: $1"
                show_help
                exit 1
            fi
            ;;
    esac
done

case $COMMAND in
    login)
        registry_login
        ;;
    logout)
        registry_logout
        ;;
    push)
        registry_login
        push_image "$IMAGE_NAME" "$IMAGE_TAG"
        ;;
    pull)
        registry_login
        pull_image "$IMAGE_NAME" "$IMAGE_TAG"
        ;;
    list)
        list_images
        ;;
    build-base-images)
        registry_login
        build_and_push_base_images
        ;;
    help|"")
        show_help
        ;;
    *)
        print_error "Unknown command: $COMMAND"
        show_help
        exit 1
        ;;
esac
