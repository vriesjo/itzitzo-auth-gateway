#!/bin/bash

# =============================================================================
# PostgreSQL Kubernetes Cluster Setup Script
# =============================================================================
# This script creates a local Kubernetes cluster using kind and deploys
# PostgreSQL as a StatefulSet.
# =============================================================================

set -e
set -e
shopt -s expand_aliases
alias kc='kubectl --kubeconfig=/Users/vriesjo/Development/Home/ordoo/cicd/vriesjo-microk8s-config.yaml'

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
CLUSTER_NAME="K8Itzitzo_PostgreSQL"
NAMESPACE="datastores"

# Colors for output
# ANSI color codes for better readability
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
NC='\033[0m' # No Color

log_info() {
    echo -e "${GREEN}[INFO]${NC} $1"
}

log_warn() {
    echo -e "${YELLOW}[WARN]${NC} $1"
}

log_error() {
    echo -e "${RED}[ERROR]${NC} $1"
}

# Check if required tools are installed
check_prerequisites() {
    log_info "Checking prerequisites..."

#    if microk8s status 2>/dev/null | grep -q "microk8s is running"; then
#        log_info "microk8s cluster is running"
#    else
#        log_error "microk8s cluster is not running"
#        exit 1
#    fi

    # Check for kubectl (or kc alias). If not found log an error else true.
    # stdout is redirected to /dev/null to suppress output.
    if ! command -v kc &> /dev/null; then
        log_error "kc (kubectl alias) is not available. Please ensure kubectl is installed and aliased as 'kc'."
        exit 1
    fi

    log_info "All prerequisites are met."
}

# Create namespace for datastores
create_namespace() {
    log_info "Creating namespace '${NAMESPACE}'..."

    kc apply -f "${SCRIPT_DIR}/namespace-datastores.yaml"

    log_info "Namespace '${NAMESPACE}' created."
}

# Deploy PostgreSQL
deploy_postgres() {
    log_info "Deploying PostgreSQL..."

    # Apply the service first
    kc apply -f "${SCRIPT_DIR}/postgres-service.yaml"

    # Apply the secret (required by statefulset)
    kc apply -f "${SCRIPT_DIR}/postgres-secret.yaml"

    # Apply the statefulset
    kc apply -f "${SCRIPT_DIR}/postgres-statefulset.yaml"

    log_info "PostgreSQL deployment applied."
}

# Create NodePort service for external access
# NodePort is needed to access PostgreSQL from outside the cluster,
# since we're running locally with microk8s.
create_nodeport_service() {
    log_info "Creating NodePort service for external access..."

    kc apply -f "${SCRIPT_DIR}/postgres-nodeport-service.yaml"

    log_info "NodePort service created. PostgreSQL accessible on localhost:5434"
}

# Wait for PostgreSQL to be ready
wait_for_postgres() {
    log_info "Waiting for PostgreSQL to be ready..."

    kc rollout status statefulset/postgres -n ${NAMESPACE} --timeout=120s

    # Wait for pod to be fully ready
    kc wait --for=condition=ready pod/postgres-0 -n ${NAMESPACE} --timeout=120s

    log_info "PostgreSQL is ready!"
}

# Create database schema
create_schema() {
    log_info "Creating database schema..."

    kc exec -n ${NAMESPACE} postgres-0 -- psql -U authgateway -d postgres -f - < "${SCRIPT_DIR}/create_schema.sql"

    log_info "Database schema created."
}

# Print connection info
print_connection_info() {
    echo ""
    echo "=============================================="
    echo -e "${GREEN}PostgreSQL Deployment Complete!${NC}"
    echo "=============================================="
    echo ""
    echo "Connection Details:"
    echo "  Host:     localhost"
    echo "  Port:     5434"
    echo "  Database: authgateway"
    echo "  Username: authgateway"
    echo "  Password: authgateway"
    echo ""
    echo "JDBC URL:"
    echo "  jdbc:postgresql://localhost:5434/authgateway"
    echo ""
    echo "Useful commands:"
    echo "  kc get pods              - List pods"
    echo "  kc logs postgres-0       - View PostgreSQL logs"
    echo "  kc exec -it postgres-0 -- psql -U authgateway -d authgateway"
    echo ""
    echo "To delete the cluster:"
    echo "  kind delete cluster --name ${CLUSTER_NAME}"
    echo ""
}

# Main execution
main() {
    log_info "Starting PostgreSQL Kubernetes cluster setup..."

    check_prerequisites
    create_namespace
    deploy_postgres
#    create_nodeport_service
    wait_for_postgres
    create_schema
    print_connection_info
}

# Run main function
main "$@"
