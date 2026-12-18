# Design: pedido-estoque-lab-rabbitmq

Data: 2026-12-17. Status: aprovado pelo usuário (opção B).

## Intenção e porquê

Aprender RabbitMQ comparando com o lab `pedido-estoque-lab-kafka`. O domínio é o mesmo (Pedidos e Estoque falando por eventos) para que a diferença esteja só na mensageria. Depois de pronto, o usuário quer testar manualmente (Postman + UI do RabbitMQ), olhar as filas e ver o código do Rabbit explicado.

## Objetivos

- Dois microsserviços Spring Boot (Java 21), `api-pedidos` e `api-estoque`, com os mesmos CRUDs, camadas, DTOs, MapStruct, Flyway, validação, tratamento de exceções, Swagger e Actuator do projeto Kafka.
- Mesmo fluxo: `POST /pedidos` salva `PENDENTE`, publica `PedidoCriado`; o Estoque processa (idempotente), publica `PedidoProcessado`; o Pedidos atualiza para `APROVADO` ou `REJEITADO`.
- Manter as garantias do lab Kafka: Transactional Outbox no Pedidos, idempotência no Estoque (`processamentos_pedido`), rejeição de negócio como resultado (não exceção), ack manual só depois de publicar a resposta, retry e dead letter.
- Usar o jeito de mercado do RabbitMQ (ver Abordagem).
- Documentação em português (README, CLAUDE.md, docs/rabbitmq.md) e roteiro de testes manuais.

## Não objetivos

- Retry com filas de espera (TTL + DLX): fica como evolução.
- Cluster, TLS, quorum queues, observabilidade, CI, Testcontainers (a máquina de desenvolvimento não tem Docker).
- Alterar qualquer coisa existente no backend-lab ou no projeto Kafka.

## Anti-objetivos (seria falha mesmo funcionando)

- Quebrar o que já roda no servidor (Kafka, Postgres, pgAdmin, Redis, Kafbat, Dockhand) ou o lab Kafka.
- Commit com Claude como co-autor.
- Misturar dados com os bancos do lab Kafka.

## Restrições

- Servidor: `ssh vieira@192.168.1.150` (Docker 29 + Compose 5, ~3 GB de RAM livres; portas 5672 e 15672 livres). Repositório do backend-lab no servidor: `~/backend-lab`.
- Dev sem Docker: testes unitários só com Mockito/Spring runner; infra só no servidor.
- backend-lab: apenas acréscimos.
- IP do servidor fixo nos `application.properties`, igual ao projeto Kafka.
- Código, comentários e commits em português.

## Abordagens consideradas

| | Abordagem | Trade-off |
|---|---|---|
| A | Filas diretas pela exchange padrão | Mais simples e parecido com o Kafka, mas não é como o mercado usa. |
| **B (escolhida)** | Exchange `topic`, routing keys, filas duráveis, publisher confirms, ack manual, retry + DLX/DLQ | Padrão de mercado, mostra todos os recursos na UI, pouca configuração extra. |
| C | B com retry em filas de espera (TTL + DLX) | Mais robusto, mas complexo demais para este lab. |

O usuário entregou o "como" e aprovou a B.

## Design

### Topologia RabbitMQ (declarada no código, com `Declarables`)

| Item | Nome | Detalhe |
|---|---|---|
| Exchange | `pedido.events` | topic, durável |
| Exchange | `pedido.dlx` | direct, durável (dead letter) |
| Fila | `estoque.pedido-criado` | binding `pedido.criado`; DLX `pedido.dlx`, routing key `estoque.pedido-criado.dlq` |
| Fila | `pedidos.pedido-processado` | binding `pedido.processado`; DLX `pedido.dlx`, routing key `pedidos.pedido-processado.dlq` |
| Fila | `estoque.pedido-criado.dlq` | ligada em `pedido.dlx` |
| Fila | `pedidos.pedido-processado.dlq` | ligada em `pedido.dlx` |

Cada serviço declara a topologia de que precisa (a declaração é idempotente). Filas e mensagens duráveis (persistentes).

### Mensagens

- JSON via `Jackson2JsonMessageConverter`, sem type headers: cada serviço mantém a sua cópia das classes de evento (mesmo contrato do Kafka: `PedidoCriado`, `PedidoProcessado`).
- `messageId` = id do pedido, para rastreio na UI.

### Publicação (Pedidos)

- `PedidoService.criar` grava o pedido e o `OutboxEvento` na mesma transação.
- `OutboxRelay` (`@Scheduled`, 1 s) publica no `RabbitTemplate` com **publisher confirms** (`correlated`) e `mandatory` + returns; só marca como publicado após o ack do broker. Garantia "pelo menos uma vez".
- O Estoque publica `PedidoProcessado` com a mesma confirmação e só então dá ack na mensagem recebida.

### Consumo

- `@RabbitListener` com `AcknowledgeMode.MANUAL`, `Channel` + `deliveryTag`. O ack é sempre o último passo.
- Retry dentro do listener container (Spring Retry): 3 tentativas, 2 s. Esgotadas, `basicNack(requeue=false)` envia à DLQ pelo DLX.
- Exceções sem retry (vão direto para a DLQ): JSON inválido (falha de conversão), `IllegalArgumentException`, `BusinessException`, `ResourceNotFoundException` no Pedidos.
- `prefetch` baixo (ex.: 10), `concurrency` 1.
- Rejeição de negócio (produto inexistente, sem saldo) continua sendo `REJEITADO`, não erro.

### Dados e portas

| | Pedidos | Estoque |
|---|---|---|
| Porta | 8083 | 8084 |
| Banco | `pedidos_rabbit` | `estoque_rabbit` |
| Pacote base | `br.com.api_pedidos` | `br.com.api_estoque` |

Os bancos são criados à mão no Postgres existente (mesmo usuário), sem tocar em `pedidos` e `estoque`. Flyway cria as tabelas (incluindo `outbox_evento` e `processamentos_pedido`).

### backend-lab (só acréscimos)

- `docker-compose.yml`: serviço `rabbitmq` (`rabbitmq:4-management`, container `backend-rabbitmq`, portas `${RABBITMQ_PORT}:5672` e `${RABBITMQ_UI_PORT}:15672`, usuário/senha por variável, volume `backend-lab_rabbitmq_data`, healthcheck `rabbitmq-diagnostics -q ping`, rede `backend-network`, `restart: unless-stopped`). Limite de memória do broker modesto.
- `.env.example` e o `.env` do servidor: `RABBITMQ_PORT=5672`, `RABBITMQ_UI_PORT=15672`, `RABBITMQ_USER`, `RABBITMQ_PASSWORD`.
- Subir só o novo serviço: `docker compose up -d rabbitmq`. Conferir antes e depois que os 6 contêineres existentes seguem de pé.
- Uma linha no README/docs do backend-lab listando o RabbitMQ.

### Testes

- Automatizados (sem Docker): `EstoqueServiceTest`, `PedidoServiceTest`, testes dos consumers (ordem processar, publicar, ack; falha não dá ack), dos producers e do `OutboxRelay`, e teste da configuração (topologia, retry).
- Manuais: roteiro no Postman + UI do RabbitMQ (`http://192.168.1.150:15672`), cobrindo aprovação, rejeição, duplicidade, JSON inválido na fila, `quantidade` nula (retry e DLQ) e resultado para pedido inexistente; observar filas, bindings, unacked, mensagens na DLQ e requeue pela UI.

### Entregáveis

- Projeto em `c:\dev\workspace\pedido-estoque-lab-rabbitmq` com `.gitignore`, README, CLAUDE.md, `docs/rabbitmq.md` e coleção Postman.
- Commits em português, **sem co-autor**; remoto `origin` = `https://github.com/victor-maciel/pedido-estoque-lab-rabbitmq.git`; push só com confirmação do usuário.

## Decisões minhas (o usuário pode corrigir)

- Filas clássicas duráveis em vez de quorum (um nó só, mais simples).
- Retry no listener container, não em filas de espera.
- Portas 8083/8084 e bancos `*_rabbit` para rodar lado a lado com o lab Kafka.
- Copiar a base (entidades, DTOs, mappers, migrations, exceções) do projeto Kafka em vez de reescrever do zero; trocar apenas a mensageria.
- Estrutura de pastas de código: `config/` (topologia, listener, retry), `producer/`, `consumer/`, `outbox/`.
- **Ajuste durante a implementação (ack):** o plano previa `acknowledge-mode=manual` com `basicAck`. No teste real, com `manual` o container não rejeita a mensagem quando o retry se esgota e ela fica presa como *unacked* em vez de ir para a DLQ. Passou-se para `acknowledge-mode=auto`: o container dá o ack só depois que o método do listener retorna (depois de processar e publicar) e rejeita sem requeue em caso de falha. A garantia é a mesma; o listener não recebe mais `Channel`.
