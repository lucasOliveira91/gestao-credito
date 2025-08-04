# Sistema de Gestão de Crédito por Lucas Daniel Borges de Oliveira

Sistema para gerenciamento de créditos de parceiros, com suporte a transações, reconciliação e notificações.

## Stack Tecnológica

- **Linguagem**: Kotlin 1.9.22 com Java 21
- **Framework**: Spring Boot 3.2.5
- **Banco de Dados**: MongoDB 6.0
- **Mensageria**: RabbitMQ 3
- **Cache**: Caffeine
- **Locks Distribuídos**: Redisson com Redis
- **Resiliência**: Resilience4j (Circuit Breaker, Retry)
- **Documentação API**: Springdoc OpenAPI
- **Cliente HTTP**: Spring WebFlux
- **Containerização**: Docker e Docker Compose

## Arquitetura

O projeto segue uma arquitetura hexagonal (também conhecida como ports and adapters), separando claramente:

- **Domínio**: Regras de negócio e modelos
- **Portas**: Interfaces que definem como o domínio interage com o mundo externo
- **Adaptadores**: Implementações concretas das portas para infraestrutura específica

## Funcionalidades

- Cadastro e gerenciamento de parceiros
- Adição e consumo de créditos
- Histórico de transações
- Mecanismo de idempotência para evitar duplicidade de transações
- Reconciliação automática de transações pendentes
- Integração com sistema de notificação para transações significativas

## Mecanismos de Resiliência e Concorrência

### Locks Distribuídos
O sistema utiliza Redisson para implementar locks distribuídos em operações críticas que exigem exclusão mútua em ambientes de alta concorrência, garantindo a consistência dos dados.

### Circuit Breaker
Implementado com Resilience4j para evitar falhas em cascata quando serviços externos estão instáveis:
- Taxa de falha limite: 50%
- Tempo de espera em estado aberto: 10 segundos
- Número de chamadas permitidas em estado semi-aberto: 5

### Retry com Backoff Exponencial
Para operações que podem falhar temporariamente:
- Máximo de tentativas: 3
- Tempo inicial de espera: 1 segundo
- Multiplicador de backoff: 2

### Cache
Utiliza Caffeine para cache em memória de dados frequentemente acessados:
- Capacidade inicial: 100 entradas
- Tamanho máximo: 1000 entradas
- Expiração: 300 segundos após escrita

## Mecanismo de Conciliação de Transações

O sistema implementa um mecanismo robusto para lidar com transações pendentes:

1. **Verificação de Transações Pendentes**: A cada 5 minutos (configurável), o sistema verifica transações que estão pendentes por mais de 30 minutos e as move para uma fila de reconciliação (DLQ).

2. **Reconciliação de Transações**: A cada 10 minutos (configurável), o sistema tenta reconciliar as transações na DLQ, com até 3 tentativas por transação.

3. **Idempotência**: Todas as operações de crédito/débito suportam chaves de idempotência para evitar duplicidade de transações.

## Integração com Sistema de Notificação

Para transações significativas (configurável por valor), o sistema envia notificações para um serviço externo:

1. As notificações são enviadas via RabbitMQ
2. Um consumidor processa as mensagens e envia para o serviço externo
3. Em caso de falha, as mensagens são movidas para uma DLQ para reprocessamento
4. O sistema implementa retry com backoff exponencial

## Requisitos

- Java 21
- Docker e Docker Compose
- MongoDB
- RabbitMQ
- Redis

## Executando a aplicação

### Com Docker Compose

1. Clone o repositório
2. Execute o comando:

```bash
docker-compose up -d
```

Isso iniciará:
- MongoDB para armazenamento de dados
- RabbitMQ para mensageria
- Redis para locks distribuídos e cache
- WireMock para simular o serviço externo de notificação
- A aplicação de gestão de crédito

A aplicação estará disponível em: http://localhost:8080

### Manualmente

1. Inicie o MongoDB:
```bash
docker run -d -p 27017:27017 --name mongodb mongo:6.0
```

2. Inicie o RabbitMQ:
```bash
docker run -d -p 5672:5672 -p 15672:15672 --name rabbitmq rabbitmq:3-management
```

3. Inicie o Redis:
```bash
docker run -d -p 6379:6379 --name redis redis:7
```

4. Inicie o WireMock:
```bash
docker run -d -p 8081:8080 -v ./wiremock:/home/wiremock --name wiremock wiremock/wiremock:2.35.0
```

5. Execute a aplicação:
```bash
./gradlew bootRun
```

## API REST

### Parceiros

- `POST /api/parceiros` - Criar um novo parceiro
- `GET /api/parceiros/{id}` - Buscar parceiro por ID
- `GET /api/parceiros` - Listar todos os parceiros
- `GET /api/parceiros/{id}/saldo` - Consultar saldo de créditos
- `POST /api/parceiros/{id}/creditos` - Adicionar créditos
- `POST /api/parceiros/{id}/debitos` - Consumir créditos

### Transações

- `GET /api/transacoes/{id}` - Buscar transação por ID
- `GET /api/transacoes/parceiro/{idParceiro}` - Buscar histórico de transações por parceiro
- `POST /api/transacoes/pendentes/verificar` - Verificar transações pendentes
- `POST /api/transacoes/reconciliar` - Reconciliar transações em DLQ

## Configuração

As principais configurações estão no arquivo `application.properties`:

```properties
# MongoDB Configuration
spring.data.mongodb.host=localhost
spring.data.mongodb.port=27017
spring.data.mongodb.database=gestao-credito

# RabbitMQ Configuration
spring.rabbitmq.host=localhost
spring.rabbitmq.port=5672
spring.rabbitmq.username=guest
spring.rabbitmq.password=guest

# Redis Configuration
spring.data.redis.host=localhost
spring.data.redis.port=6379

# Cache Configuration
spring.cache.type=caffeine
spring.cache.caffeine.spec=initialCapacity=100,maximumSize=1000,expireAfterWrite=300s

# Notification Service Configuration
notificacao.servico.url=http://localhost:8081/api/notificacoes
notificacao.valor.limite=1000.00
notificacao.retry.max-tentativas=3
notificacao.retry.delay-inicial=1000

# Reconciliation Configuration
reconciliacao.max-tentativas=3
reconciliacao.intervalo-verificacao=300000
reconciliacao.intervalo-reconciliacao=600000
reconciliacao.tempo-pendente-minutos=30
```

## Exemplos de Uso

### Criar um Parceiro

```bash
curl -X POST http://localhost:8080/api/parceiros \
  -H "Content-Type: application/json" \
  -d '{
    "id": "parceiro1",
    "nome": "Parceiro Teste",
    "email": "parceiro@teste.com",
    "saldoInicial": 0
  }'
```

### Adicionar Créditos

```bash
curl -X POST http://localhost:8080/api/parceiros/parceiro1/creditos \
  -H "Content-Type: application/json" \
  -d '{
    "valor": 1000,
    "descricao": "Adição de créditos",
    "idempotencyKey": "key-123456"
  }'
```

### Consumir Créditos

```bash
curl -X POST http://localhost:8080/api/parceiros/parceiro1/debitos \
  -H "Content-Type: application/json" \
  -d '{
    "valor": 500,
    "descricao": "Consumo de créditos",
    "idempotencyKey": "key-654321"
  }'
```

### Verificar Transações Pendentes

```bash
curl -X POST http://localhost:8080/api/transacoes/pendentes/verificar
```

### Reconciliar Transações

```bash
curl -X POST http://localhost:8080/api/transacoes/reconciliar
```