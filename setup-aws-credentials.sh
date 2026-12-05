#!/bin/bash

# ==================================================
# Script para configurar credenciales AWS
# ==================================================
# 
# Uso:
#   ./setup-aws-credentials.sh
#
# Te pedirá:
#   1. AWS Access Key ID
#   2. AWS Secret Access Key
#   3. Región (default: us-west-2)

set -e

RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m'

print_header() {
    echo ""
    echo -e "${BLUE}╔════════════════════════════════════════════════════════════╗${NC}"
    echo -e "${BLUE}║${NC} $1"
    echo -e "${BLUE}╚════════════════════════════════════════════════════════════╝${NC}"
    echo ""
}

print_success() {
    echo -e "${GREEN}✅ $1${NC}"
}

print_error() {
    echo -e "${RED}❌ $1${NC}"
}

print_info() {
    echo -e "${BLUE}ℹ️  $1${NC}"
}

print_warning() {
    echo -e "${YELLOW}⚠️  $1${NC}"
}

# Main
main() {
    print_header "Configurador de Credenciales AWS"
    
    print_info "Necesitas obtener nuevas credenciales de:"
    echo "  • AWS Educate: https://www.awseducate.com"
    echo "  • AWS Free Tier: https://aws.amazon.com"
    echo ""
    
    # Crear directorio si no existe
    mkdir -p ~/.aws
    
    # Pedir credenciales
    echo ""
    print_info "Proporciona tus nuevas credenciales AWS:"
    echo ""
    
    read -p "AWS Access Key ID: " access_key
    read -sp "AWS Secret Access Key: " secret_key
    echo ""
    
    read -p "Región (default: us-west-2): " region
    region=${region:-us-west-2}
    
    # Validar entrada
    if [ -z "$access_key" ] || [ -z "$secret_key" ]; then
        print_error "Credenciales no pueden estar vacías"
        exit 1
    fi
    
    # Crear archivo de credenciales
    cat > ~/.aws/credentials << EOF
[default]
aws_access_key_id = $access_key
aws_secret_access_key = $secret_key
EOF
    
    # Crear archivo de config
    cat > ~/.aws/config << EOF
[default]
region = $region
output = json
EOF
    
    # Dar permisos
    chmod 600 ~/.aws/credentials
    chmod 600 ~/.aws/config
    
    print_success "Credenciales configuradas"
    
    # Verificar
    echo ""
    print_info "Verificando credenciales..."
    
    if aws sts get-caller-identity &> /dev/null; then
        ACCOUNT_ID=$(aws sts get-caller-identity --query Account --output text)
        USER_ARN=$(aws sts get-caller-identity --query Arn --output text)
        
        print_success "Credenciales válidas"
        echo ""
        echo "Detalles:"
        echo "  Account ID: $ACCOUNT_ID"
        echo "  User ARN:   $USER_ARN"
        echo "  Region:     $region"
        echo ""
    else
        print_error "Credenciales no válidas. Verifica Access Key y Secret Key"
        exit 1
    fi
    
    # Próximos pasos
    echo ""
    print_header "Próximos Pasos"
    
    echo "1. Ir al directorio de Terraform:"
    echo "   cd '/Users/joscelynne/Documents/github/Cloud Native I/terraform'"
    echo ""
    echo "2. Inicializar Terraform:"
    echo "   ./deploy.sh init dev"
    echo ""
    echo "3. Planificar despliegue:"
    echo "   ./deploy.sh plan dev"
    echo ""
    echo "4. Aplicar cambios:"
    echo "   ./deploy.sh apply dev"
    echo ""
}

main "$@"
