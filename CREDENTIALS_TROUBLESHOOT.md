# 🔑 Solución: Credenciales AWS Expiradas

**Problema**: `AWS was not able to validate the provided access credentials`

**Causa**: Las credenciales del laboratorio AWS Academy han expirado.

**Solución**: Obtener nuevas credenciales.

---

## ✅ Solución Paso a Paso

### **Paso 1: Obtener Nuevas Credenciales**

**Opción A: AWS Educate (Para estudiantes DUOC)**

```
1. Ve a: https://www.awseducate.com
2. Click en "Sign In"
3. Usa tu email de DUOC
4. Click en "AWS Console"
5. Acceso a $100-200 créditos NUEVOS
6. En la consola, ve a: IAM → Users → Security Credentials
7. Copia: Access Key ID + Secret Access Key
```

**Opción B: AWS Free Tier (Personal)**

```
1. Ve a: https://aws.amazon.com/es/free
2. Click en "Crear cuenta de AWS"
3. Registra con:
   - Email
   - Contraseña
   - Tarjeta de crédito (no se cobra en Free Tier)
4. Espera verificación (email + SMS)
5. En la consola: IAM → Security Credentials
6. Copia: Access Key ID + Secret Access Key
```

---

### **Paso 2: Configurar Credenciales Localmente**

**Opción A: Script Automático (Recomendado)**

```bash
# Ejecutar script
bash "/Users/joscelynne/Documents/github/Cloud Native I/setup-aws-credentials.sh"

# Te pedirá:
# - AWS Access Key ID
# - AWS Secret Access Key
# - Región (default: us-west-2)
```

**Opción B: Configuración Manual**

```bash
# Usar AWS CLI
aws configure

# Te pedirá:
# AWS Access Key ID: [PEGAR TU ACCESS KEY]
# AWS Secret Access Key: [PEGAR TU SECRET KEY]
# Default region name: us-west-2
# Default output format: json
```

---

### **Paso 3: Verificar Credenciales**

```bash
# Verificar que funcionan
aws sts get-caller-identity

# Output esperado:
# {
#     "UserId": "AIDACKCEVSQ6C2EXAMPLE",
#     "Account": "123456789012",
#     "Arn": "arn:aws:iam::123456789012:user/joscelyn"
# }
```

Si ves esto ✅ **Las credenciales funcionan**

---

### **Paso 4: Desplegar con Terraform**

Ahora que tienes credenciales válidas:

```bash
# Ir a directorio terraform
cd "/Users/joscelynne/Documents/github/Cloud Native I/terraform"

# Inicializar Terraform
./deploy.sh init dev

# Planificar cambios
./deploy.sh plan dev

# Aplicar cambios (crear infraestructura)
./deploy.sh apply dev

# Ver resultados
./deploy.sh outputs dev
```

---

## 🔐 Mejores Prácticas para Credenciales

### **1. NUNCA Hardcodear Credenciales**

```bash
# ❌ NUNCA HAGAS ESTO
export AWS_ACCESS_KEY_ID="AKIA..."
export AWS_SECRET_ACCESS_KEY="wJal..."

# ✅ SIEMPRE USA ~/.aws/credentials
aws configure
```

### **2. Usar Perfiles Diferentes**

```bash
# Crear perfil para development
aws configure --profile dev

# Crear perfil para producción
aws configure --profile prod

# Usar perfil específico
AWS_PROFILE=dev terraform plan
```

### **3. Rotar Credenciales Regularmente**

```bash
# En AWS IAM:
# 1. Crear nuevo Access Key
# 2. Actualizar ~/.aws/credentials
# 3. Eliminar Access Key antiguo
# 4. Repetir cada 90 días
```

### **4. Usar Roles IAM (En Producción)**

En lugar de Access Keys, usar:
- **EC2 Instance Roles**
- **Lambda Execution Roles**
- **ECS Task Roles**

```hcl
# En Terraform
resource "aws_iam_role" "example" {
  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Action = "sts:AssumeRole"
      Effect = "Allow"
      Principal = {
        Service = "ec2.amazonaws.com"
      }
    }]
  })
}
```

---

## 🛡️ Seguridad de Credenciales

### **Proteger tu Archivo de Credenciales**

```bash
# Ver permisos actuales
ls -la ~/.aws/credentials

# Deben ser: -rw------- (600)
# Si no, corregir:
chmod 600 ~/.aws/credentials
chmod 700 ~/.aws
```

### **Nunca Commitear Credenciales**

```bash
# En .gitignore
~/.aws/credentials
~/.aws/config
*.pem
*.key
.env
.env.local
```

### **Si Accidetalmente Commiteas Credenciales**

```bash
# 1. Revocar inmediatamente en AWS IAM
# 2. Eliminar del historio de Git
git filter-branch --tree-filter 'rm ~/.aws/credentials' HEAD

# 3. Force push
git push --force-with-lease

# 4. Crear nuevas credenciales
```

---

## 🆘 Troubleshooting Común

### **Error: "InvalidClientTokenId"**

```
Error: InvalidClientTokenId
  The security token included in the request is invalid.
```

**Causa**: Access Key ID incorrecto  
**Solución**: Verificar que copiaste correctamente el Access Key

```bash
# Verificar
aws sts get-caller-identity
# Si falla, volver a copiar credentials
```

---

### **Error: "InvalidSignatureException"**

```
Error: InvalidSignatureException
  The request signature we calculated does not match the signature you provided.
```

**Causa**: Secret Access Key incorrecto  
**Solución**: Verificar que copiaste completamente la Secret Key

```bash
# Reconfigure
aws configure
# Pega de nuevo: AWS Secret Access Key
```

---

### **Error: "UnauthorizedOperation"**

```
Error: UnauthorizedOperation
  You are not authorized to perform this operation.
```

**Causa**: User IAM sin permisos suficientes  
**Solución**: Agregar permisos en AWS IAM

En AWS Console:
```
IAM → Users → [Tu usuario] → Permissions → Add Policy

Adjuntar: AdministratorAccess (para dev)
Adjuntar: AmazonEC2FullAccess + AmazonRDSFullAccess + ... (para prod)
```

---

### **Error: "NoCredentialProviders"**

```
Error: NoCredentialProviders
  no valid providers in chain
```

**Causa**: No hay credenciales configuradas  
**Solución**: Ejecutar setup

```bash
bash "/Users/joscelynne/Documents/github/Cloud Native I/setup-aws-credentials.sh"

# O manual
aws configure
```

---

## 📊 Cuál es tu Situación

### **Tienes:**
- ✅ Credenciales del lab expiradas en `~/.aws/credentials`
- ✅ Código Terraform listo en `terraform/`
- ✅ Script helper `setup-aws-credentials.sh`

### **Necesitas:**
- Obtener nuevas credenciales (AWS Educate o Free Tier)
- Ejecutar setup script
- Desplegar con Terraform

---

## 🚀 Próximos Pasos

### **HOY:**
1. Registrate en AWS Educate o Free Tier
2. Obtén nuevo Access Key + Secret Key
3. Ejecuta: `bash setup-aws-credentials.sh`
4. Verifica: `aws sts get-caller-identity`

### **ESTA SEMANA:**
1. `cd terraform`
2. `./deploy.sh plan dev`
3. `./deploy.sh apply dev`
4. Accede a tu aplicación

---

## ✨ Resumen

| Paso | Acción | Comando |
|------|--------|---------|
| 1 | Obtener creds | AWS Educate / Free Tier |
| 2 | Configurar | `bash setup-aws-credentials.sh` |
| 3 | Verificar | `aws sts get-caller-identity` |
| 4 | Desplegar | `./deploy.sh apply dev` |

---

## 📞 Soporte

Si algo falla:

1. **Verificar acceso**: `aws sts get-caller-identity`
2. **Ver error específico**: `terraform plan -var-file="dev.tfvars"` 
3. **Verificar permisos IAM**: Algunas acciones pueden estar restringidas
4. **Revisar región**: `aws configure get region`

---

**¡A por esas nuevas credenciales! 🚀**

Generado: 30 de Noviembre de 2026
