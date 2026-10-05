#!/bin/bash

set -e
shopt -s expand_aliases
alias kc='kubectl --kubeconfig=/Users/vriesjo/Development/Home/ordoo/cicd/vriesjo-microk8s-config.yaml'

# Colors for output
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m' # No Color

# Function to check if kc alias is available
check_kubectl() {
    if ! command -v kc &> /dev/null; then
        echo -e "${RED}❌ kc (kubectl alias) not found. Please ensure kubectl is installed and aliased as 'kc'.${NC}"
        exit 1
    fi
}

# Function to check if Tekton is installed
check_tekton() {
    if ! kc get crd pipelines.tekton.dev &> /dev/null; then
        echo -e "${RED}❌ Tekton Pipelines not found in cluster.${NC}"
        echo -e "${YELLOW}Install Tekton Pipelines first:${NC}"
        echo "kc apply --filename https://storage.googleapis.com/tekton-releases/pipeline/1.0.2/release.yaml"
        exit 1
    fi
    echo -e "${GREEN}✅ Tekton Pipelines found${NC}"
}

create_secret() {
    local secret_name=$1
    local namespace=$2
    local ssh_key_path=$3
    local known_host_path=$4

    if [[ ! -f "$ssh_key_path" ]]; then
        echo -e "${RED}❌ SSH key file '$ssh_key_path' not found.${NC}"
        exit 1
    fi

    if kc get secret "$secret_name" -n "$namespace" &> /dev/null; then
        echo -e "${YELLOW}⚠️  Secret '$secret_name' already exists in namespace '$namespace'. Skipping creation.${NC}"
    else
        echo -e "${BLUE}🔐 Creating secret '$secret_name' in namespace '$namespace'...${NC}"
        kc create secret generic "$secret_name" \
            --from-file=ssh-privatekey="$ssh_key_path" \
            --from-file=known_hosts="$known_host_path" \
            --type=kubernetes.io/ssh-auth \
            -n "$namespace"
        echo -e "${GREEN}✅ Secret '$secret_name' created successfully${NC}"
    fi
}

create_ghcr_secret() {
    local secret_name=$1
    local namespace=$2
    local ghcr_token=$3
    if kc get secret "$secret_name" -n "$namespace" &> /dev/null; then
        echo -e "${YELLOW}⚠️  GHCR Secret '$secret_name' already exists in namespace '$namespace'. Skipping creation.${NC}"
    else
        kc create secret docker-registry "$secret_name" \
            --docker-server=ghcr.io \
            --docker-username=vriesjo \
            --docker-password=$ghcr_token \
            -n "$namespace"

        kc annotate secret ghcr-secret -n $namespace "tekton.dev/docker-0=https://ghcr.io"

         echo -e "${GREEN}✅ GHCR Secret '$secret_name' created successfully${NC}"
    fi
}

main() {
    local NAMESPACE="$1"
    local GHCR_TOKEN="$2"

    SSH_SECRET_NAME="ssh-key-secret"
    SSH_KEY_PATH="$HOME/.ssh/id_rsa"
    KNOWN_HOST_PATH="$HOME/.ssh/known_hosts"
    GHCR_SECRET_NAME="ghcr-secret"

    echo -e "${BLUE}🔍 Checking prerequisites...${NC}"
    check_kubectl
    check_tekton

    create_secret "$SSH_SECRET_NAME" "$NAMESPACE" "$SSH_KEY_PATH" "$KNOWN_HOST_PATH"
    create_ghcr_secret "$GHCR_SECRET_NAME" "$NAMESPACE" "$GHCR_TOKEN"
}

# Run main function
# NAMESPACE should be passed as an argument when running the script
main "$@"

