# HikariTech — DSY1107 Desarrollo Cloud Native I

Sistema de e-commerce gaming con arquitectura de microservicios Spring Boot, mensajería RabbitMQ y Kafka, autenticación con AWS Cognito y frontend Angular.

**Integrantes:** Carolina Celis · Rodrigo Delgadillo

---

## Arquitectura del sistema

```
Frontend Angular (localhost:4200)
        │
        │  OAuth 2.0 Authorization Code + PKCE
        ▼
  AWS Cognito (IDaaS)
        │  JWT (Bearer token)
        ▼
  AWS API Gateway  ─── valida JWT ───────────────────────┐
        │                                                 │
   /api/productos                                   /api/pedidos
        │                                                 │
        ▼                                                 ▼
  ms-productos :8081                          ms-pedidos :8082
  RDS Aurora MySQL                            RDS Aurora MySQL
  (pedidos360_productos)                      (pedidos360_pedidos)
        │                                                 │
        └──────────────── RabbitMQ ───────────────────────┘
                               │
                     ms-rabbit-admin :8083
                     (administra broker)

  Clúster Kafka (3 Zookeepers + 3 Brokers)
        │
  ms-kafka-admin :8084
  (administra tópicos y consumer groups)
        │
  Kafka UI :8090
```

> El diagrama muestra el despliegue en AWS. **En local** (`docker-compose.full.yml`) no hay
> API Gateway: el frontend llama directo a los microservicios en `localhost:8081`–`8084`,
> MySQL corre en un contenedor y cada microservicio valida el JWT si se define `JWK_SET_URI`.

---

## Microservicios

| Microservicio | Puerto | Descripción |
|---|---|---|
| ms-productos | 8081 | Catálogo de productos, integrado con RabbitMQ y Kafka |
| ms-pedidos | 8082 | Gestión de compras, integrado con RabbitMQ y Kafka |
| ms-rabbit-admin | 8083 | Administración REST de colas, exchanges y bindings RabbitMQ |
| ms-kafka-admin | 8084 | Administración REST de tópicos y consumer groups Kafka |

---

## Mensajería RabbitMQ

### Exchanges y colas

**pedidos.exchange** (DIRECT):
- `pedido.creado` → cola `pedidos.notificacion` → DLQ `pedidos.notificacion.dlq`
- `pedido.estado` → cola `pedidos.auditoria` → DLQ `pedidos.auditoria.dlq`
- Dead-Letter Exchange: `pedidos.dlx`

**productos.exchange** (TOPIC):
- `producto.creado` → cola `productos.inventario` → DLQ `productos.inventario.dlq`
- `producto.#` → cola `productos.log` → DLQ `productos.log.dlq`
- Dead-Letter Exchange: `productos.dlx`

### Flujo de notificaciones por email (JavaMailSender SMTP Gmail)

- Al crear un pedido → `NotificacionConsumer` envía email de confirmación
- Al cambiar estado → `AuditoriaConsumer` envía email de actualización
- Destinatario: `clienteEmail` (claim `email` del JWT). Si el token no lo trae (el access token
  de Cognito no lo incluye), se usa `MAIL_DEMO_RECIPIENT` (por defecto `gamehikari.tech@gmail.com`)
- En errores → `basicNack(requeue=false)` → mensaje va a DLQ → se registra en log
- En producción: reemplazar SMTP Gmail por AWS SES cambiando solo variables de entorno

---

## Mensajería Kafka

### Clúster (docker-compose.kafka.yml)

- 3 nodos Zookeeper (puertos 2181, 2182, 2183) formando quórum
- 3 brokers Kafka (puertos 9092, 9093, 9094) con replication factor 3
- `acks=all` + `min.insync.replicas=2`: escritura confirmada con al menos 2 réplicas
- Kafka UI en http://localhost:8090

### Tópicos

| Tópico | Producido por | Particiones | Réplicas | Retención |
|---|---|---|---|---|
| `pedidos-eventos` | ms-pedidos | 3 | 3 | 7 días |
| `pedidos-auditoria` | ms-pedidos | 3 | 3 | 30 días |
| `productos-eventos` | ms-productos | 3 | 3 | 7 días |
| `productos-inventario` | ms-productos | 3 | 3 | compact |
| `<tópico>.DLT` (×4) | Spring Kafka | 3 | 3 | 30 días |

La clave del mensaje es el `id` de la entidad, garantizando orden por partición.

---

## Prerrequisitos

**Con Docker (recomendado):** Docker Desktop y Node.js 18+.

**Sin Docker para los microservicios:** además Java 17+, Maven 3.x y acceso al RDS de AWS
(MySQL Workbench para administrarlo).

---

## Levantar todo con Docker (un solo comando)

`backend/docker-compose.full.yml` levanta MySQL, el clúster RabbitMQ de 2 nodos (rabbit2 se
une solo a rabbit1), el clúster Kafka (3 Zookeeper + 3 brokers + Kafka UI) y los 4
microservicios. No necesita Java, Maven ni la base de datos de AWS: solo Docker Desktop.

```powershell
cd backend
docker compose -f docker-compose.full.yml up -d --build
```

La primera vez tarda varios minutos (descarga imágenes y compila los microservicios).
Después, el frontend se levanta aparte con `cd frontend` y `npm start`.

| Servicio | URL |
|---|---|
| Frontend | http://localhost:4200 |
| ms-productos / ms-pedidos / ms-rabbit-admin / ms-kafka-admin | http://localhost:8081 … 8084 |
| RabbitMQ (nodo 1 / nodo 2) | http://localhost:15672 / http://localhost:15673 (guest/guest) |
| Kafka UI | http://localhost:8090 |
| MySQL | localhost:3307 (root/root) |

Opcional, en un archivo `backend/.env`:
- `JWK_SET_URI=https://cognito-idp.us-east-1.amazonaws.com/us-east-1_FiIcrh4Jk/.well-known/jwks.json`
  activa la validación del JWT (sin token → 401, con token → 200).
- `MAIL_PASSWORD=...` (contraseña de aplicación de Gmail) para que ms-pedidos envíe correos.

Comandos útiles:

```powershell
docker compose -f docker-compose.full.yml ps                  # estado de los 14 contenedores
docker compose -f docker-compose.full.yml logs -f ms-pedidos  # logs de un servicio
docker exec rabbit1 rabbitmqctl cluster_status                # clúster de 2 nodos
docker compose -f docker-compose.full.yml down                # apagar (los datos quedan en volúmenes)
```

> No lo levantes junto con `docker-compose.yml`, `docker-compose.cluster.yml` ni
> `docker-compose.kafka.yml`: usan los mismos puertos y nombres de contenedor.

---

## Levantar en local (sin Docker para los microservicios)

> En modo local los microservicios arrancan **sin validar JWT** (`JWK_SET_URI` vacío → `permitAll`).

### 1. RabbitMQ (nodo único)

```powershell
cd backend
docker compose up -d
```

Verifica en http://localhost:15672 (usuario: `guest` / contraseña: `guest`)

### 2. Kafka + Kafka UI

```powershell
cd backend
docker compose -f docker-compose.kafka.yml up -d
```

Verifica en http://localhost:8090

### 3. Microservicios (4 terminales separadas)

**Terminal 1 — ms-productos (:8081)**
```powershell
cd backend\ms-productos
$env:DB_HOST="pedidos360-db.cim02rcogyo2.us-east-1.rds.amazonaws.com"
$env:DB_PORT="3306"; $env:DB_NAME="pedidos360_productos"
$env:DB_USER="admin"; $env:DB_PASSWORD="TU_CLAVE"; $env:DB_USE_SSL="true"
mvn spring-boot:run
```

**Terminal 2 — ms-pedidos (:8082)**
```powershell
cd backend\ms-pedidos
$env:DB_HOST="pedidos360-db.cim02rcogyo2.us-east-1.rds.amazonaws.com"
$env:DB_PORT="3306"; $env:DB_NAME="pedidos360_pedidos"
$env:DB_USER="admin"; $env:DB_PASSWORD="TU_CLAVE"; $env:DB_USE_SSL="true"
$env:MAIL_PASSWORD="TU_APP_PASSWORD_GMAIL"
mvn spring-boot:run
```

**Terminal 3 — ms-rabbit-admin (:8083)**
```powershell
cd backend\ms-rabbit-admin
mvn spring-boot:run
```

**Terminal 4 — ms-kafka-admin (:8084)**
```powershell
cd backend\ms-kafka-admin
mvn spring-boot:run
```

**Terminal 5 — Frontend (:4200)**
```powershell
cd frontend
npm install   # solo la primera vez
npm start
```

Abre http://localhost:4200

> `npm start` usa `environment.ts`: el frontend llama directo a los microservicios en
> `localhost:8081`–`8084`. Para usar las URLs de API Gateway en AWS: `npm run start:aws`.
>
> Para probar la validación del JWT en local (sin token → 401, con token → 200), arranca
> los microservicios con
> `$env:JWK_SET_URI="https://cognito-idp.us-east-1.amazonaws.com/us-east-1_FiIcrh4Jk/.well-known/jwks.json"`.
> ms-pedidos reenvía el JWT del usuario a ms-productos al descontar stock.

### 4. Verificación de salud

| Servicio | URL |
|---|---|
| RabbitMQ Management | http://localhost:15672 |
| Kafka UI | http://localhost:8090 |
| ms-productos health | http://localhost:8081/actuator/health |
| ms-pedidos health | http://localhost:8082/actuator/health |
| ms-rabbit-admin health | http://localhost:8083/actuator/health |
| ms-kafka-admin health | http://localhost:8084/actuator/health |

> `/actuator/health` responde `UP` cuando el servicio está arriba y conectado a sus dependencias.

### 5. Documentación interactiva (Swagger)

| Servicio | URL |
|---|---|
| ms-productos | http://localhost:8081/swagger-ui.html |
| ms-pedidos | http://localhost:8082/swagger-ui.html |
| ms-rabbit-admin | http://localhost:8083/swagger-ui.html |
| ms-kafka-admin | http://localhost:8084/swagger-ui.html |

---

## Pruebas

Cada microservicio tiene pruebas unitarias que se ejecutan al compilar:

```powershell
cd backend\ms-pedidos
mvn test
```

| Microservicio | Qué prueban |
|---|---|
| ms-pedidos | Rechazo de pedido sin stock, reenvío del JWT a ms-productos, 401 sin token y CORS |
| ms-productos | Búsqueda y eliminación de productos (`ProductoServiceTest`) |
| ms-rabbit-admin | Llamadas a la API Management: listar, crear y eliminar colas (`RabbitAdminServiceTest`) |
| ms-kafka-admin | Arranque del contexto de Spring (`MsKafkaAdminApplicationTests`) |

`mvn package` compila y corre las pruebas; falla si alguna no pasa.

---

## Configurar para AWS

### 1. Cognito (User Pool ya configurado)

- `userPoolId`: `us-east-1_FiIcrh4Jk`
- Grupos: `Admin` y `Cliente` (mapeados a `ROLE_Admin` / `ROLE_Cliente` en `CognitoJwtConverter`)
- Flujo: OAuth 2.0 Authorization Code + PKCE desde Cognito Hosted UI

Para activar validación JWT en los microservicios:
```
JWK_SET_URI=https://cognito-idp.us-east-1.amazonaws.com/us-east-1_FiIcrh4Jk/.well-known/jwks.json
```

### 2. RDS Aurora MySQL (ya configurado)

- Endpoint: `pedidos360-db.cim02rcogyo2.us-east-1.rds.amazonaws.com`
- Bases de datos: `pedidos360_productos` y `pedidos360_pedidos`
- El schema se crea automáticamente con `ddl-auto: update` al primer arranque

### 3. API Gateway (un API REST por microservicio)

| Microservicio | Invoke URL (stage test) |
|---|---|
| ms-productos | `https://52iq3voy8b.execute-api.us-east-1.amazonaws.com/test` |
| ms-pedidos | `https://ncp6y73mt0.execute-api.us-east-1.amazonaws.com/test` |
| ms-rabbit-admin | `https://6b91dqiq83.execute-api.us-east-1.amazonaws.com/test` |
| ms-kafka-admin | Pendiente de crear |

Cada API tiene un **Cognito Authorizer** configurado para validar JWT del User Pool `us-east-1_FiIcrh4Jk`.

### 4. RabbitMQ clúster en EC2

```bash
# Levantar clúster de 2 nodos
docker compose -f docker-compose.cluster.yml up -d

# Unir nodos (ejecutar después de ~15 segundos)
docker exec rabbit2 rabbitmqctl stop_app
docker exec rabbit2 rabbitmqctl reset
docker exec rabbit2 rabbitmqctl join_cluster rabbit@rabbit1
docker exec rabbit2 rabbitmqctl start_app

# Verificar clúster
docker exec rabbit1 rabbitmqctl cluster_status
```

### 5. Kafka clúster en EC2

```bash
# Levantar clúster Kafka (3 Zookeepers + 3 brokers + Kafka UI)
docker compose -f docker-compose.kafka.yml up -d

# Verificar que los brokers están activos
docker exec kafka1 kafka-broker-api-versions --bootstrap-server localhost:9092
```

---

## Endpoints principales

> **Autorización (modo Cognito):** grupos de Cognito → `ROLE_Admin` / `ROLE_Cliente` via `CognitoJwtConverter`.
> En **modo local** (`JWK_SET_URI` vacío) todo es `permitAll`.

### ms-productos (:8081)

| Método | Ruta | Descripción | Rol |
|---|---|---|---|
| GET | `/api/productos` | Listar productos (filtro por `?categoria=`) | Público |
| GET | `/api/productos/categorias` | Listar categorías | Público |
| GET | `/api/productos/{id}` | Detalle producto | Público |
| POST | `/api/productos` | Crear producto | Admin |
| PUT | `/api/productos/{id}` | Actualizar producto | Admin |
| DELETE | `/api/productos/{id}` | Eliminar producto | Admin |
| PATCH | `/api/productos/{id}/stock` | Descontar stock | Autenticado |

### ms-pedidos (:8082)

| Método | Ruta | Descripción | Rol |
|---|---|---|---|
| GET | `/api/pedidos` | Mis pedidos (clienteId del token) | Autenticado |
| GET | `/api/pedidos/todos` | Todos los pedidos | Admin |
| GET | `/api/pedidos/{id}` | Detalle (propietario o Admin) | Autenticado |
| POST | `/api/pedidos` | Crear pedido | Autenticado |
| PATCH | `/api/pedidos/{id}/estado` | Cambiar estado | Admin |

### ms-rabbit-admin (:8083)

> Todos los endpoints requieren rol **Admin** en modo Cognito.

| Método | Ruta | Descripción |
|---|---|---|
| GET | `/admin/queues` | Listar colas |
| POST | `/admin/queues` | Crear cola |
| GET | `/admin/queues/{nombre}` | Detalle de una cola |
| DELETE | `/admin/queues/{nombre}` | Eliminar cola |
| GET | `/admin/exchanges` | Listar exchanges |
| POST | `/admin/exchanges` | Crear exchange |
| DELETE | `/admin/exchanges/{nombre}` | Eliminar exchange |
| GET | `/admin/bindings` | Listar bindings |
| POST | `/admin/bindings` | Crear binding |
| DELETE | `/admin/bindings/{exchange}/{cola}/{routingKey}` | Eliminar binding |
| GET | `/admin/overview` | Resumen del broker |

### ms-kafka-admin (:8084)

> Todos los endpoints requieren rol **Admin** en modo Cognito.

| Método | Ruta | Descripción |
|---|---|---|
| GET | `/kafka-admin/topics` | Listar tópicos |
| POST | `/kafka-admin/topics` | Crear tópico |
| GET | `/kafka-admin/topics/{nombre}` | Detalle + configuraciones |
| PATCH | `/kafka-admin/topics/{nombre}/config` | Actualizar configuraciones dinámicas |
| DELETE | `/kafka-admin/topics/{nombre}` | Eliminar tópico |
| GET | `/kafka-admin/consumer-groups` | Listar consumer groups |
| GET | `/kafka-admin/consumer-groups/{groupId}` | Detalle consumer group |
| DELETE | `/kafka-admin/consumer-groups/{groupId}` | Eliminar consumer group |
| GET | `/kafka-admin/consumer-groups/{groupId}/offsets` | Offsets y lag por partición |
| GET | `/kafka-admin/cluster` | Info del clúster (brokers, controlador) |

---

## Variables de entorno

| Variable | Descripción | Default |
|---|---|---|
| `DB_HOST` | Host del RDS MySQL | `localhost` |
| `DB_PORT` | Puerto MySQL | `3306` |
| `DB_NAME` | Nombre de la base de datos | según microservicio |
| `DB_USER` | Usuario MySQL | `root` |
| `DB_PASSWORD` | Contraseña MySQL | `root` |
| `DB_USE_SSL` | Habilitar SSL para RDS | `false` |
| `JWK_SET_URI` | JWKS URI de Cognito (activa validación JWT) | vacío |
| `KAFKA_BOOTSTRAP_SERVERS` | Brokers Kafka | `localhost:9092,localhost:9093,localhost:9094` |
| `RABBITMQ_HOST` | Host RabbitMQ | `localhost` |
| `RABBITMQ_USER` | Usuario RabbitMQ | `guest` |
| `RABBITMQ_PASSWORD` | Contraseña RabbitMQ | `guest` |
| `RABBITMQ_ADMIN_URL` | URL Management API RabbitMQ | `http://localhost:15672/api` |
| `RABBITMQ_ERLANG_COOKIE` | Cookie para clúster RabbitMQ | — |
| `SPRING_RABBITMQ_ADDRESSES` | Lista de nodos RabbitMQ (reemplaza host/port; la usa el compose completo) | — |
| `MAIL_PASSWORD` | Contraseña de aplicación Gmail | vacío |
| `MAIL_USERNAME` | Cuenta Gmail remitente | `gamehikari.tech@gmail.com` |
| `MAIL_DEMO_RECIPIENT` | Destinatario cuando el JWT no trae email | `gamehikari.tech@gmail.com` |
| `PRODUCTOS_SERVICE_URL` | URL de ms-productos (usado por ms-pedidos) | `http://localhost:8081` |

Ver `backend/.env.example` para la lista completa.

---

## Estructura del repositorio

```
HikariTech/
├── backend/
│   ├── ms-pedidos/              Spring Boot :8082
│   │   └── messaging/           PedidoProducer, NotificacionConsumer,
│   │                            AuditoriaConsumer, EmailService
│   │   └── kafka/               PedidoKafkaProducer, PedidoKafkaConsumer
│   ├── ms-productos/            Spring Boot :8081
│   │   └── messaging/           ProductoProducer, InventarioConsumer, ProductoLogConsumer
│   │   └── kafka/               ProductoKafkaProducer, ProductoKafkaConsumer
│   ├── ms-rabbit-admin/         Spring Boot :8083 — administración RabbitMQ
│   ├── ms-kafka-admin/          Spring Boot :8084 — administración Kafka
│   ├── scripts/
│   │   ├── sql/                 Scripts DDL (RDS y MySQL del compose)
│   │   └── setup-ec2.sh         Instalación en Ubuntu EC2
│   ├── docker-compose.yml               RabbitMQ local (nodo único)
│   ├── docker-compose.cluster.yml       RabbitMQ clúster 2 nodos (EC2)
│   ├── docker-compose.kafka.yml         Kafka 3 brokers + 3 Zookeepers + Kafka UI
│   ├── docker-compose.full.yml          Todo junto: MySQL + RabbitMQ x2 + Kafka + 4 microservicios
│   ├── docker/rabbitmq/cluster.conf     Formación automática del clúster RabbitMQ
│   └── .env.example                     Plantilla de variables de entorno
├── frontend/                    Angular 17 + AWS Amplify v6 (Cognito PKCE)
│   └── src/
│       ├── app/
│       │   ├── core/            Guards, interceptors, auth service, role service
│       │   └── features/        Productos, pedidos, admin (rabbit + kafka)
│       └── environments/
│           ├── environment.ts       Desarrollo local
│           ├── environment.aws.ts   Desarrollo contra API Gateway (npm run start:aws)
│           └── environment.prod.ts  Producción (API Gateway URLs)
└── README.md
```

---

## Buenas prácticas implementadas

- **Seguridad:** JWT validado en cada microservicio via `CognitoJwtConverter`, sesiones sin estado, CSRF deshabilitado
- **Mensajería confiable:** ACK manual en RabbitMQ y Kafka, DLQ/DLT para mensajes fallidos, logging estructurado
- **Alta disponibilidad Kafka:** replication factor 3, `acks=all`, `min.insync.replicas=2`
- **Configuración externalizada:** todas las credenciales por variables de entorno, sin secretos en código
- **Separación de capas:** controllers → services → repositories, productores/consumidores desacoplados
- **Versionamiento:** buenas prácticas Git, `.env` excluido del repositorio
