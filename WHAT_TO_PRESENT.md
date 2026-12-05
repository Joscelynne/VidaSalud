# 📋 Qué Presentar en el Examen Transversal

**Fecha**: 30 de Noviembre de 2026  
**Examen**: DSY1107 Cloud Native I  
**Formato**: Presentación + Demostración  
**Duración Estimada**: 20-30 minutos

---

## 🎯 Estrategia de Presentación

### **Acto 1: Introducción (2-3 minutos)**

**Muestra**:
1. **Pantalla compartida**: README.md del repositorio
2. **Diagrama de arquitectura**: ARQUITECTURA_AWS_BACKUP.md (versión visual)
3. **Breve descripción**:
   > "VidaSalud es una plataforma cloud-native de gestión de atenciones médicas. Utiliza React 19 en el frontend, Spring Boot 3.4.3 en el backend, y está desplegada en AWS con RabbitMQ para mensajería asíncrona. Todo integrado con Azure AD para autenticación centralizada."

---

## 🏗️ Acto 2: Arquitectura (3-5 minutos)

### **Qué Mostrar**:

1. **Diagrama de Arquitectura** (descarga la imagen SVG que creé):
   ```
   Usuarios → Azure AD → ALB → Frontend (EC2) + BFF (EC2) → RDS + RabbitMQ
   ```

2. **Componentes Principales**:
   - [ ] Screenshot del VPC en AWS Console (si aún tienes acceso)
   - [ ] Archivo `docker-compose.yml` (muestra cómo funciona localmente)
   - [ ] Stack técnico en tabla (Frontend/Backend/Infraestructura)

3. **Explain**: 
   > "La arquitectura está separada en 3 capas: Presentación (React), Lógica (Spring Boot BFF) y Datos (PostgreSQL + RabbitMQ). Cada componente es escalable independientemente."

---

## 🔐 Acto 3: Seguridad (3-5 minutos)

### **Qué Mostrar**:

1. **Autenticación**:
   ```bash
   # Mostrar archivo: src/auth/msalConfig.ts
   # Explica: OAuth2 con Azure AD, JWT tokens
   ```

2. **Autorización (RBAC)**:
   - [ ] Mostrar `RoleGuard.tsx` (protege rutas en Frontend)
   - [ ] Mostrar `SecurityConfig.java` (protege endpoints en Backend)
   - [ ] Explicar 4 roles: Admin, Recepcionista, Paciente, Auditor

3. **Respuestas de Error**:
   ```java
   // Mostrar en IDE:
   CustomAuthenticationEntryPoint.java  // 401
   CustomAccessDeniedHandler.java       // 403
   ```
   > "Si un usuario intenta acceder sin JWT, recibe 401. Si falta rol, recibe 403, todo en JSON normalizado."

---

## 💬 Acto 4: Mensajería Asíncrona (4-5 minutos)

### **Qué Mostrar**:

1. **Topología RabbitMQ**:
   ```
   Exchanges: direct, topic, dlx
   Queues: 3 principales + 3 DLQ
   Acknowledgement: MANUAL (basicAck / basicNack)
   ```

2. **Código**:
   - [ ] `AppointmentEventProducer.java` (publica eventos)
   - [ ] `AppointmentCreationConsumer.java` (consume eventos)
   - [ ] Mostrar cómo funciona ACK/NACK

3. **Demo RabbitMQ Management**:
   ```bash
   # Si aún tiene acceso local
   docker-compose up  # Levanta RabbitMQ localmente
   http://localhost:15672  # Muestra las colas
   ```

4. **Explain**:
   > "Cuando se crea una cita, se publica un evento en RabbitMQ. El consumidor lo procesa de forma asíncrona. Si falla, va a Dead Letter Queue para revisión manual. Esto desacopla el frontend del backend."

---

## 🚀 Acto 5: CI/CD (3-4 minutos)

### **Qué Mostrar**:

1. **GitHub Actions Workflow**:
   ```yaml
   # Mostrar: .github/workflows/bff-ci-cd.yml
   # Explica:
   # - Trigger: push a main
   # - Job 1: Tests (mvn test)
   # - Job 2: Deploy (self-hosted runner en EC2)
   # - Health check automático
   # - Rollback en caso de fallo
   ```

2. **Flujo**:
   ```
   Código → GitHub → Tests (ubuntu) → Build Docker → Push ECR 
   → Deploy EC2 → Health Check → Rollback if FAIL
   ```

3. **Mostrar en GitHub**:
   - [ ] Actions tab
   - [ ] Workflow runs (mostrar alguno con status GREEN/RED)
   - [ ] Logs de ejecución

4. **Explain**:
   > "Cada push a main dispara tests automáticos. Si pasan, se construye la imagen Docker y se despliega en EC2. Si la salud falla, hace rollback automático a la versión anterior."

---

## 📊 Acto 6: Base de Datos (2-3 minutos)

### **Qué Mostrar**:

1. **Schema PostgreSQL**:
   ```sql
   -- Mostrar: ms-vidasalud-bff/src/main/resources/db/migration/
   -- V1__create_appointment_table.sql
   -- V2__migrate_existing_appointments.sql
   -- V3__create_notifications_table.sql
   ```

2. **Migraciones Flyway**:
   > "Flyway gestiona versionado automático del schema. Cada nuevo cambio es una migración V<N>. Garantiza consistencia entre ambientes."

3. **Configuración**:
   ```yaml
   # Mostrar en application.yml
   spring.jpa.hibernate.ddl-auto=validate
   spring.flyway.locations=classpath:db/migration
   ```

---

## 👥 Acto 7: Roles y Permisos (2-3 minutos)

### **Qué Mostrar**:

1. **Frontend Guards**:
   ```typescript
   // Mostrar: src/guards/RoleGuard.tsx
   // Explica: Bloquea acceso si rol no es permitido
   ```

2. **Backend Annotations**:
   ```java
   // Mostrar: @PreAuthorize("hasRole('ADMIN')")
   // En controladores
   ```

3. **Roles implementados**:
   - [ ] **Admin**: Acceso total + `/api/admin/amqp/**`
   - [ ] **Recepcionista**: Crear citas
   - [ ] **Paciente**: Ver mis citas
   - [ ] **Auditor**: Logs y reportes

---

## 🧪 Acto 8: Demostración (Opcional pero Poderosa)

### **Si tienes Docker funcionando**:

```bash
# Terminal 1: Levantar stack completo
cd Cloud\ Native\ I
docker-compose up --build

# Esperar ~30s a que todo inicie
# Terminal 2: Probar endpoints

# 1. Health check
curl http://localhost:8080/actuator/health

# 2. Sin autenticación (debe fallar)
curl http://localhost:8080/api/appointments
# Esperado: 401 Unauthorized

# 3. Ver colas RabbitMQ
curl -u vidasalud:vidasalud_local_2026 \
  http://localhost:15672/api/queues
# Esperado: JSON con 6 colas

# 4. Acceder al Frontend
open http://localhost:3000
# Debería redirigir a Azure AD login
```

### **Si NO tienes Docker**:
- Muestra screenshots del git history
- Explica los pasos verbalmente
- Proyecta el código en IDE

---

## 📸 Qué Llevar (En Pantalla)

### **Obligatorio**:
- [x] Código fuente (en IDE)
- [x] Este documento (Markdown)
- [x] Diagrama de arquitectura (imagen)
- [x] README.md abierto

### **Recomendado**:
- [x] Terminal con `docker-compose up` corriendo
- [x] GitHub Actions tab abierto
- [x] AWS Console (si tienes acceso)
- [x] RabbitMQ Management (http://localhost:15672)

### **Backup** (si todo falla):
- [x] Presentación PowerPoint/Google Slides
- [x] Screenshots de la demo
- [x] Documentación impresa

---

## 🗣️ Guión de Presentación (Recomendado)

```
"Buenos días/tardes. Voy a presentar VidaSalud, una plataforma cloud-native 
para gestión de atenciones médicas.

[Muestra arquitectura]
La arquitectura consta de 3 capas:
1. Frontend: React 19 con MSAL para autenticación
2. Backend: Spring Boot 3.4.3 como BFF
3. Data: PostgreSQL y RabbitMQ para datos y mensajería

[Explica seguridad]
Implementamos OAuth2 con Azure AD. Los usuarios autenticados reciben un JWT 
que valida el backend. También implementamos RBAC con 4 roles.

[Muestra RabbitMQ]
Para desacoplar servicios, usamos RabbitMQ con topología específica: 
3 exchanges, 6 queues (3 principales y 3 Dead Letter Queues).

[Muestra CI/CD]
El pipeline automatiza tests, build y deploy. Cada push a main 
ejecuta tests, crea imagen Docker y despliega en EC2. 
Si falla health check, hace rollback automático.

[Demo en vivo si es posible]
Como pueden ver, el sistema está funcionando localmente con 
docker-compose. Frontend en 3000, Backend en 8080, RabbitMQ en 15672.

Preguntas?"
```

---

## ✅ Checklist Pre-Examen

### **48 Horas Antes**:
- [x] Revisar todos los archivos creados (ARQUITECTURA_AWS_BACKUP.md, etc.)
- [x] Practicar el guión
- [x] Verificar que Docker Compose funciona
- [x] Testear todos los endpoints con curl

### **Mañana del Examen**:
- [x] Verificar conexión a internet
- [x] Abrir IDE con código fuente
- [x] Terminal lista con docker-compose
- [x] Tener todos los archivos markdown abiertos
- [x] Screenshot del diagrama de arquitectura
- [x] GitHub Actions tab abierto

### **Durante el Examen**:
- [x] Habla claro y pausado
- [x] Muestra el código mientras explicas
- [x] Sé honesto si algo no funciona (prepárate para explicar por qué)
- [x] Mantén contacto visual (si es presencial)
- [x] Escucha las preguntas completamente antes de responder
- [x] Defiende tus decisiones de arquitectura

---

## 🎓 Preguntas Esperadas (y Respuestas)

### **P1: "¿Por qué usaste Spring Boot en lugar de Node.js/Python?"**
> "Spring Boot ofrece un stack completo: seguridad integrada, transacciones ACID, 
> y un ecosistema maduro. Para este caso de uso empresarial, es más robusto."

### **P2: "¿Cómo manejas los errores en RabbitMQ?"**
> "Con Dead Letter Queues. Si un mensaje falla, se envía a la DLQ 
> correspondiente. Un administrativo lo revisa y decide si reintentar o descartar."

### **P3: "¿Qué pasa si RDS falla?"**
> "Configuramos Multi-AZ en AWS, que hace failover automático a réplica 
> en otra zona de disponibilidad en segundos."

### **P4: "¿Cómo escalas el sistema?"**
> "Con Auto Scaling Groups. Cuando CPU > 70%, AWS lanza nuevas instancias EC2. 
> El ALB distribuye tráfico automáticamente."

### **P5: "¿Dónde guardas las credenciales?"**
> "En AWS Secrets Manager. Las instancias EC2 las recuperan en tiempo de ejecución. 
> Nunca están en código fuente."

### **P6: "¿Cómo aseguras que solo Admins accedan a /api/admin/amqp/**?"**
> "Con @PreAuthorize en Spring Security. El JWT contiene los roles del usuario. 
> Si no tiene ADMIN, recibe 403 Forbidden."

### **P7: "¿Qué monitoreo tienes?"**
> "CloudWatch recopila logs y métricas. Health checks cada 30s. 
> Si un endpoint falla, el ALB lo marca como 'Unhealthy' y deja de enviar tráfico."

---

## 🌟 Puntos para Destacar

1. ✨ **Separación de responsabilidades**: Frontend/Backend/Datos desacoplados
2. ✨ **Security first**: OAuth2, JWT, RBAC desde el inicio
3. ✨ **Resiliencia**: Multi-AZ, health checks, rollback automático
4. ✨ **Automatización**: CI/CD completo, cero pasos manuales
5. ✨ **Observabilidad**: Logs centralizados, métricas, trazabilidad
6. ✨ **Escalabilidad**: Stateless services, auto-scaling
7. ✨ **Documentación**: Completa y detallada (archivos MD)
8. ✨ **Código limpio**: TypeScript + Java, sin tech debt

---

## 💡 Diferenciadores

**Comparado con otros estudiantes, TÚ tienes**:
- ✅ Documentación completa (5 archivos MD)
- ✅ Diagrama visual de arquitectura
- ✅ Scripts de recuperación (si se pierde el lab)
- ✅ Múltiples niveles de seguridad
- ✅ Mensajería asíncrona compleja (con DLQ)
- ✅ Pipeline CI/CD real (no solo local)
- ✅ Código probado (JUnit + Mockito)
- ✅ Preparación para escala empresarial

---

## 🎬 Timeline de Presentación (Sugerido)

```
0:00  - 0:30   Introducción + hola a evaluadores
0:30  - 1:30   Muestra README + Stack técnico
1:30  - 4:30   Arquitectura (diagrama + componentes)
4:30  - 7:00   Seguridad (Auth + RBAC)
7:00  - 11:30  RabbitMQ + mensajería asíncrona
11:30 - 15:00  CI/CD + GitHub Actions
15:00 - 17:00  Base de datos + migraciones
17:00 - 18:30  Demostración en vivo
18:30 - 20:30  Preguntas y respuestas
```

---

## 📌 Recordatorios Finales

1. **No improvises**: Tienes documentación, úsala
2. **Sé honesto**: Si algo no funcionó, explica por qué (y lo que aprendiste)
3. **Muestra proceso**: No solo el resultado final
4. **Defiende decisiones**: Explain WHY, no solo WHAT
5. **Escucha atentamente**: Las preguntas son oportunidades de lucir
6. **Mantén ritmo**: No hables muy rápido ni muy lento
7. **Haz pausas**: Deja respirar al evaluador

---

## 🏆 Al Final de la Presentación

Termina con:

> "VidaSalud demuestra los principios de cloud-native computing: 
> separación de capas, seguridad desde el inicio, resiliencia automática, 
> observabilidad, y automatización total. Está lista para escalar a producción 
> real con credenciales y certificados apropiados.
> 
> Gracias por la oportunidad de presentar este proyecto."

---

**¡MUCHO ÉXITO EN TU EXAMEN! 🚀**

Generado: 30 de Noviembre de 2026
