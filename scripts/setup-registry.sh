#!/bin/bash

RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m'

REGISTRY_USER="whanos"
REGISTRY_PASSWORD=""
REGISTRY_PORT="5000"
UI_PORT="5001"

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

generate_password() {
    openssl rand -base64 32 | tr -d "=+/" | cut -c1-25
}

check_prerequisites() {
    print_status "Checking prerequisites..."

    if ! command -v docker &> /dev/null; then
        print_error "Docker is not installed or not in PATH"
        exit 1
    fi

    if ! command -v docker-compose &> /dev/null && ! docker compose version &> /dev/null; then
        print_error "Docker Compose is not installed or not in PATH"
        exit 1
    fi

    if ! command -v htpasswd &> /dev/null; then
        print_error "htpasswd is not installed. Install apache2-utils (Ubuntu/Debian) or httpd-tools (CentOS/RHEL)"
        exit 1
    fi

    print_success "All prerequisites are installed"
}

setup_auth() {
    print_status "Setting up authentication..."

    mkdir -p "$(dirname "$0")/../registry/auth"

    if [ -z "$REGISTRY_PASSWORD" ]; then
        REGISTRY_PASSWORD=$(generate_password)
        print_warning "Generated password for user '$REGISTRY_USER': $REGISTRY_PASSWORD"
        echo "Please save this password securely!"
    fi

    htpasswd -Bbn "$REGISTRY_USER" "$REGISTRY_PASSWORD" > "$(dirname "$0")/../registry/auth/htpasswd"

    if [ $? -eq 0 ]; then
        print_success "Authentication file created successfully"
    else
        print_error "Failed to create authentication file"
        exit 1
    fi
}

start_registry() {
    print_status "Starting Whanos Docker Registry..."

    cd "$(dirname "$0")/../registry" || exit 1

    if docker compose version &> /dev/null; then
        docker compose up -d
    else
        docker-compose up -d
    fi

    if [ $? -eq 0 ]; then
        print_success "Whanos Docker Registry started successfully!"
        print_status "Registry is available at: http://localhost:$REGISTRY_PORT"
        print_status "Registry UI is available at: http://localhost:$UI_PORT"
        print_status "Username: $REGISTRY_USER"
        print_status "Password: $REGISTRY_PASSWORD"
    else
        print_error "Failed to start Whanos Docker Registry"
        exit 1
    fi
}

stop_registry() {
    print_status "Stopping Whanos Docker Registry..."

    cd "$(dirname "$0")/../registry" || exit 1

    if docker compose version &> /dev/null; then
        docker compose down
    else
        docker-compose down
    fi

    print_success "Whanos Docker Registry stopped"
}

show_status() {
    cd "$(dirname "$0")/../registry" || exit 1

    if docker compose version &> /dev/null; then
        docker compose ps
    else
        docker-compose ps
    fi
}

show_help() {
    echo "Usage: $0 [COMMAND] [OPTIONS]"
    echo ""
    echo "Commands:"
    echo "  start     Start the Whanos Docker Registry"
    echo "  stop      Stop the Whanos Docker Registry"
    echo "  restart   Restart the Whanos Docker Registry"
    echo "  status    Show registry status"
    echo "  logs      Show registry logs"
    echo "  help      Show this help message"
    echo ""
    echo "Options for 'start' command:"
    echo "  -u, --user USERNAME      Registry username (default: whanos)"
    echo "  -p, --password PASSWORD  Registry password (default: auto-generated)"
    echo "  --registry-port PORT     Registry port (default: 5000)"
    echo "  --ui-port PORT          UI port (default: 5001)"
    echo ""
    echo "Examples:"
    echo "  $0 start                                    # Start with default settings"
    echo "  $0 start -u admin -p mypassword            # Start with custom credentials"
    echo "  $0 stop                                     # Stop the registry"
    echo "  $0 logs                                     # Show logs"
}

show_logs() {
    cd "$(dirname "$0")/../registry" || exit 1

    if docker compose version &> /dev/null; then
        docker compose logs -f
    else
        docker-compose logs -f
    fi
}

COMMAND=""
while [[ $# -gt 0 ]]; do
    case $1 in
        start|stop|restart|status|logs|help)
            COMMAND="$1"
            shift
            ;;
        -u|--user)
            REGISTRY_USER="$2"
            shift 2
            ;;
        -p|--password)
            REGISTRY_PASSWORD="$2"
            shift 2
            ;;
        --registry-port)
            REGISTRY_PORT="$2"
            shift 2
            ;;
        --ui-port)
            UI_PORT="$2"
            shift 2
            ;;
        *)
            print_error "Unknown option: $1"
            show_help
            exit 1
            ;;
    esac
done

case $COMMAND in
    start)
        check_prerequisites
        setup_auth
        start_registry
        ;;
    stop)
        stop_registry
        ;;
    restart)
        stop_registry
        sleep 2
        check_prerequisites
        start_registry
        ;;
    status)
        show_status
        ;;
    logs)
        show_logs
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
