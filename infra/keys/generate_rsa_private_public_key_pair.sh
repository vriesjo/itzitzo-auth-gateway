#!/bin/bash


# Generate a 2048-bit RSA private key in PEM (PKCS#8) format
openssl genpkey -algorithm RSA -out private_key.pem -pkeyopt rsa_keygen_bits:2048

# Check if the private key is in PKCS#8 format (should start with '-----BEGIN PRIVATE KEY-----')
if ! grep -q "BEGIN PRIVATE KEY" private_key.pem; then
  echo "Converting private key to PKCS#8 format..."
  openssl pkcs8 -topk8 -inform PEM -outform PEM -in private_key.pem -out private_key_pkcs8.pem -nocrypt
  mv private_key_pkcs8.pem private_key.pem
fi

# Extract the public key in PEM format
openssl rsa -in private_key.pem -pubout -out public_key.pem

# Encode the private key to base64 (single line, no line breaks)
#JWT_PRIVATE_KEY_BASE64=$(base64 < private_key.pem | tr -d '\n')

# Encode the public key to base64 (single line, no line breaks)
#JWT_PUBLIC_KEY_BASE64=$(base64 < public_key.pem | tr -d '\n')

# 1. Extract the raw Base64 part only (removing the ----- lines)
# 2. Decode that once to get raw bytes
# 3. Base64 encode it again into a single line for your .env
JWT_PRIVATE_KEY_BASE64=$(grep -v '^-' private_key.pem | tr -d '\n')
JWT_PUBLIC_KEY_BASE64=$(grep -v '^-' public_key.pem | tr -d '\n')

echo "\nAdd the following lines to your .env file (or update existing values):"
echo "JWT_PRIVATE_KEY_BASE64=$JWT_PRIVATE_KEY_BASE64"
echo "JWT_PUBLIC_KEY_BASE64=$JWT_PUBLIC_KEY_BASE64"
echo "\nNote: JWT_PRIVATE_KEY_BASE64 must be a PKCS#8 key (-----BEGIN PRIVATE KEY-----). This script ensures the correct format."
