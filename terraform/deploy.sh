#!/bin/bash

# ==================================================
# Terraform Deployment Script for VidaSalud
# ==================================================
# 
# Uso:
#   ./deploy.sh init dev          # Inicializar en dev
#   ./deploy.sh plan dev          # Planificar en dev
#   ./deploy.sh apply dev         # Aplicar en dev
#   ./deploy.sh destroy dev       # Destruir en dev
#   ./deploy.sh outputs dev       # Ver outputs en dev

set -e

# Colors
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m' # No Color

# ==================================================
# FUNCIONES
# ==================================================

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

print_warning() {
    echo -e "${YELLOW}⚠️  $1${NC}"
}

print_info() {
    echo -e "${BLUE}ℹ️  $1${NC}"
}

# Validar argumentos
validate_args() {
    if [ $# -lt 1 ]; then
        print_error "Faltan argumentos"
        print_usage
        exit 1
    fi

    ACTION=$1
    ENVIRONMENT=${2:-dev}

    if [[ ! "$ENVIRONMENT" =~ ^(dev|staging|prod)$ ]]; then
        print_error "Ambiente inválido: $ENVIRONMENT"
        print_error "Usar: dev, staging, prod"
        exit 1
    fi

    if [[ ! "$ACTION" =~ ^(init|plan|apply|destroy|outputs|refresh)$ ]]; then
        print_error "Acción inválida: $ACTION"
        print_usage
        exit 1
    fi
}

print_usage() {
    cat << EOF

${BLUE}Uso:${NC}
  ./deploy.sh <action> <environment>

${BLUE}Acciones:${NC}
  init        Inicializar Terraform
  plan        Crear plan de despliegue (DRY RUN)
  apply       Aplicar cambios (desplegar)
  destroy     Destruir todos los recursos
  outputs     Ver outputs del despliegue
  refresh     Actualizar state desde AWS

${BLUE}Ambientes:${NC}
  dev         Desarrollo (micro instances)
  staging     Staging (small instances)
  prod        Producción (small instances, Multi-AZ)

${BLUE}Ejemplos:${NC}
  ./deploy.sh init dev              # Inicializar dev
  ./deploy.sh plan dev              # Ver cambios en dev
  ./deploy.sh apply dev             # Desplegar dev
  ./deploy.sh destroy prod          # Destruir producción
  ./deploy.sh outputs staging       # Ver outputs staging

EOF
}

# Verificar requisitos
check_requirements() {
    print_info "Verificando requisitos..."

    if ! command -v terraform &> /dev/null; then
        print_error "Terraform no está instalado"
        exit 1
    fi

    if ! command -v aws &> /dev/null; then
        print_error "AWS CLI no está instalado"
        exit 1
    fi

    # Verificar credenciales AWS
    if ! aws sts get-caller-identity &> /dev/null; then
        print_error "Credenciales AWS no válidas. Ejecutar: aws configure"
        exit 1
    fi

    ACCOUNT_ID=$(aws sts get-caller-identity --query Account --output text)
    print_success "AWS Account: $ACCOUNT_ID"

    TERRAFORM_VERSION=$(terraform version -json 2>/dev/null | jq -r '.terraform_version')
    print_success "Terraform: $TERRAFORM_VERSION"
}

# Crear backup de state (antes de cambios)
backup_state() {
    local tfvars=$1
    local state_file="terraform.tfstate"
    
    if [ -f "$state_file" ]; then
        local backup_file="terraform.tfstate.backup.$(date +%Y%m%d_%H%M%S)"
        cp "$state_file" "$backup_file"
        print_info "Backup de state: $backup_file"
    fi
}

# ==================================================
# ACCIONES
# ==================================================

action_init() {
    print_header "Inicializando Terraform para $ENVIRONMENT"
    
    terraform init
    
    print_success "Terraform inicializado"
    print_info "Próximo paso: ./deploy.sh plan $ENVIRONMENT"
}

action_plan() {
    print_header "Planificando despliegue en $ENVIRONMENT"
    
    local tfvars="${ENVIRONMENT}.tfvars"
    local tfplan="${ENVIRONMENT}.tfplan"
    
    if [ ! -f "$tfvars" ]; then
        print_error "Archivo $tfvars no encontrado"
        exit 1
    fi
    
    print_info "Variables: $tfvars"
    
    terraform plan -var-file="$tfvars" -out="$tfplan"
    
    print_success "Plan generado: $tfplan"
    print_info "Revisar plan anterior y ejecutar:"
    print_info "  ./deploy.sh apply $ENVIRONMENT"
}

action_apply() {
    print_header "Aplicando cambios en $ENVIRONMENT"
    
    local tfvars="${ENVIRONMENT}.tfvars"
    local tfplan="${ENVIRONMENT}.tfplan"
    
    if [ ! -f "$tfvars" ]; then
        print_error "Archivo $tfvars no encontrado"
        exit 1
    fi
    
    # Usar plan previo si existe
    if [ -f "$tfplan" ]; then
        print_info "Usando plan previo: $tfplan"
        backup_state "$tfvars"
        terraform apply "$tfplan"
    else
        print_warning "No se encontró plan previo"
        print_info "Ejecutando con variables: $tfvars"
        
        read -p "¿Continuar? (s/n) " -n 1 -r
        echo
        if [[ ! $REPLY =~ ^[Ss]$ ]]; then
            print_info "Cancelado"
            exit 1
        fi
        
        backup_state "$tfvars"
        terraform apply -var-file="$tfvars" -auto-approve
    fi
    
    print_success "Despliegue completado"
    print_info "Ver outputs: ./deploy.sh outputs $ENVIRONMENT"
}

action_destroy() {
    print_header "Destruyendo infraestructura en $ENVIRONMENT"
    
    local tfvars="${ENVIRONMENT}.tfvars"
    
    if [ ! -f "$tfvars" ]; then
        print_error "Archivo $tfvars no encontrado"
        exit 1
    fi
    
    print_warning "⚠️  ESTO ELIMINARÁ TODOS LOS RECURSOS EN $ENVIRONMENT"
    print_warning "⚠️  BASES DE DATOS: Será eliminada"
    print_warning "⚠️  BACKUPS: Se perderán"
    echo ""
    
    read -p "Escribe 'confirmar $ENVIRONMENT' para continuar: " confirm
    
    if [ "$confirm" != "confirmar $ENVIRONMENT" ]; then
        print_info "Destrucción cancelada"
        exit 0
    fi
    
    backup_state "$tfvars"
    terraform destroy -var-file="$tfvars" -auto-approve
    
    print_success "Infraestructura destruida"
}

action_outputs() {
    print_header "Outputs de $ENVIRONMENT"
    
    if [ ! -f "terraform.tfstate" ]; then
        print_error "No hay state file. Ejecutar despliegue primero"
        exit 1
    fi
    
    echo ""
    terraform output
    echo ""
    
    # Outputs específicos útiles
    echo -e "${BLUE}╔════════════════════════════════════════════════════════════╗${NC}"
    echo -e "${BLUE}║${NC} Accesos Rápidos"
    echo -e "${BLUE}╚════════════════════════════════════════════════════════════╝${NC}"
    echo ""
    
    ALB_DNS=$(terraform output -raw alb_dns_name 2>/dev/null || echo "N/A")
    API_GW_URL=$(terraform output -raw api_gateway_url 2>/dev/null || echo "N/A")
    RDS_ENDPOINT=$(terraform output -raw rds_address 2>/dev/null || echo "N/A")
    MESSAGING_IP=$(terraform output -raw messaging_private_ip 2>/dev/null || echo "N/A")
    
    echo -e "${GREEN}HTTPS Endpoint:${NC} $API_GW_URL"
    echo -e "${GREEN}ALB Directo:${NC}    http://$ALB_DNS"
    echo -e "${GREEN}RDS PostgreSQL:${NC} $RDS_ENDPOINT:5432"
    echo -e "${GREEN}Messaging EC2:${NC}  $MESSAGING_IP"
    echo ""
    
    # Comandos útiles
    echo -e "${BLUE}Comandos útiles:${NC}"
    echo "  # Conectar a RDS"
    echo "  psql -h $RDS_ENDPOINT -U vidasalud -d vidasalud"
    echo ""
    echo "  # Ver credenciales en Secrets Manager"
    echo "  aws secretsmanager get-secret-value --secret-id vidasalud/rds/prod"
    echo "  aws secretsmanager get-secret-value --secret-id vidasalud/messaging/prod"
    echo ""
}

action_refresh() {
    print_header "Actualizando state desde AWS"
    
    local tfvars="${ENVIRONMENT}.tfvars"
    
    if [ ! -f "$tfvars" ]; then
        print_error "Archivo $tfvars no encontrado"
        exit 1
    fi
    
    terraform refresh -var-file="$tfvars"
    
    print_success "State actualizado"
}

# ==================================================
# MAIN
# ==================================================

main() {
    # Cambiar a directorio terraform
    SCRIPT_DIR="$( cd "$( dirname "${BASH_SOURCE[0]}" )" && pwd )"
    cd "$SCRIPT_DIR"
    
    # Validar argumentos
    validate_args "$@"
    
    # Verificar requisitos
    check_requirements
    
    # Ejecutar acción
    case $ACTION in
        init)
            action_init
            ;;
        plan)
            action_plan
            ;;
        apply)
            action_apply
            ;;
        destroy)
            action_destroy
            ;;
        outputs)
            action_outputs
            ;;
        refresh)
            action_refresh
            ;;
        *)
            print_error "Acción desconocida: $ACTION"
            exit 1
            ;;
    esac
}

# Ejecutar
main "$@"
