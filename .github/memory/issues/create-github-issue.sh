#!/bin/bash
# create_github_issue.sh
# Usage: ./create_github_issue.sh "<issue-title>" <body-file-path>

set -e

# Function to print usage instructions
usage() {
  echo "Usage: $0 \"<issue-title>\" <body-file-path>"
  echo "Example: $0 \"Feature: Asymmetric JWT Signing (Cognito-style)\" .github/memory/issues/feature-asymmetric-jwt-signing.md"
}

# Check for correct number of arguments
if [ "$#" -ne 2 ]; then
  usage
  exit 1
fi

ISSUE_TITLE="$1"
BODY_FILE="$2"

# Check if gh CLI is installed
if ! command -v gh >/dev/null 2>&1; then
  echo "Error: GitHub CLI (gh) is not installed. Please install it from https://cli.github.com/"
  exit 2
fi

# Check if body file exists
if [ ! -f "$BODY_FILE" ]; then
  echo "Error: Body file '$BODY_FILE' does not exist."
  exit 3
fi

# Unset GITHUB_TOKEN to force interactive authentication
unset GITHUB_TOKEN

echo "Starting GitHub authentication..."
gh auth login

echo "Creating GitHub issue..."
gh issue create --title "$ISSUE_TITLE" --body-file "$BODY_FILE"

