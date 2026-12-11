# 坊市 Foro

**一个基于 Spring Cloud Alibaba 的微服务电商交易平台。**

> 唐代长安设坊市：坊有墙、市有门，日中击鼓开市，日入击钲闭市。
> 本项目借这套制度组织代码——每个业务域是一坊，边界清晰、数据自治；网关是市门，统一鉴权与路由；交易是市，开闭有时序。

---

## 目录

- [项目简介](#项目简介)
- [系统架构](#系统架构)
- [模块职责](#模块职责)
- [技术栈](#技术栈)
- [核心链路](#核心链路)
- [数据模型](#数据模型)
- [关键设计](#关键设计)
- [快速开始](#快速开始)
- [目录结构](#目录结构)
- [后续演进](#后续演进)

---

## 项目简介

平台按电商交易域拆分为 6 个可独立部署的服务，配合 2 个公共模块，覆盖「商品浏览 → 加购 → 下单 → 支付 → 履约/关闭」的完整闭环。

仓库分为两部分：`backend/` 是 Spring Cloud Alibaba 微服务后端，`front/` 是三套可直接运行的静态站点（商城前台、商品管理、运营控制台）。前端不依赖构建工具，由 nginx 托管并反向代理到网关。

- **服务边界即数据边界**：每个服务独占一个数据库，跨库一致性由分布式事务保证，不共享表。
- **统一入口**：所有外部请求经网关，鉴权、路由、用户上下文透传在网关一层完成。
- **配置与注册集中管理**：服务发现与配置下发均由 Nacos 承担，配置支持热更新。
- **事件驱动**：订单超时关闭、支付成功通知通过 RabbitMQ 异步解耦，不依赖轮询。

## 系统架构

```mermaid
flowchart TB
    C["浏览器 · front/portal<br/>nginx :18080"] --> G["foro-gateway :8080<br/>JWT 鉴权 · 动态路由"]

    subgraph 业务服务
        G --> I["item-service :8081<br/>商品 · 库存"]
        G --> CA["cart-service :8082<br/>购物车"]
        G --> T["trade-service :8083<br/>订单 · 履约"]
        G --> P["pay-service :8084<br/>支付通道"]
        G --> U["user-service :8085<br/>账户 · 地址"]
    end

    subgraph 基础设施
        N[("Nacos<br/>注册中心 + 配置中心")]
        MQ[["RabbitMQ<br/>延迟队列"]]
        DB[("MySQL 8<br/>每服务独立库")]
    end

    T -. OpenFeign .-> I
    T -. OpenFeign .-> CA
    T -. OpenFeign .-> P
    CA -. OpenFeign .-> I
    T --> MQ
    P --> MQ
    MQ --> T
    I --> DB
    T --> DB
    P --> DB
    U --> DB
    CA --> DB
    G -. 路由订阅 .-> N
    I -. 注册 / 配置 .-> N
    T -. 注册 / 配置 .-> N
```

## 模块职责

| 模块 | 端口 | 职责 |
|---|---|---|
| `foro-gateway` | 8080 | 统一入口。JWT 校验、白名单放行、用户 ID 透传（`user-info` 请求头）、路由表从 Nacos 动态加载 |
| `item-service` | 8081 | 商品信息、分类与价格的多条件分页检索；库存查询与扣减 |
| `cart-service` | 8082 | 购物车增删改查，按用户维度隔离，下单后清理已结算条目 |
| `trade-service` | 8083 | 订单主表与明细、物流信息；创建订单、关闭订单、订单状态流转 |
| `pay-service` | 8084 | 支付单生成与状态维护，支持微信、支付宝、余额三类渠道；支付结果通过 MQ 回传交易服务 |
| `user-service` | 8085 | 登录签发 Token、用户信息、收货地址 |
| `foro-api` | — | 服务间调用的契约层：Feign 客户端、DTO、降级工厂 |
| `foro-common` | — | 公共能力：统一响应 `R`、分页对象、全局异常处理、用户上下文、MyBatis-Plus / MVC / MQ 配置 |

## 技术栈

### 接入层

| 技术 | 版本 | 用途 |
|---|---|---|
| Spring Cloud Gateway | 2021.0.3 | 统一网关，路由转发与全局过滤器 |
| Spring Security Crypto | — | 网关与用户服务共用 JWT 解析逻辑 |
| JJWT + RSA 密钥库 | `foro.jks` | 非对称签名，Token 有效期 30 分钟 |
| Knife4j（OpenAPI2） | — | 在线接口文档，各服务挂载在 `/doc.html` |

> 本仓库为后端服务集合，前端（Web / 移动端）不在其中；接口可直接通过 Knife4j 页面调试。

### 服务层

| 技术 | 版本 | 用途 |
|---|---|---|
| Spring Boot | 2.7.12 | 应用基座 |
| Spring Cloud | 2021.0.3 | 微服务治理能力 |
| Spring Cloud Alibaba | 2021.0.4.0 | Nacos / Sentinel / Seata 集成 |
| Spring Cloud OpenFeign | 随 Cloud | 声明式服务调用 |
| OkHttp | 随 Feign | Feign 底层 HTTP 客户端，替换默认实现 |
| Seata（AT 模式） | 随 SCA | `@GlobalTransactional` 跨服务事务 |

### 数据层

| 技术 | 版本 | 用途 |
|---|---|---|
| MySQL | 8.0.23 | 业务数据存储，每服务独立库 |
| MyBatis-Plus | 3.5.3.1 | ORM 与条件构造器，分页插件，逻辑删除与自动填充 |
| HikariCP | 随 Boot | 数据库连接池 |

### 中间件

| 中间件 | 用途 |
|---|---|
| **Nacos** | 服务注册发现；配置中心。各服务通过 `shared-configs` 共享 `shared-jdbc`、`shared-log`、`shared-swagger`、`shared-sentinel`、`shared-feign`、`shared-seata`、`shared-amqp` 等配置；网关额外订阅 `gateway-routes.json` 实现路由热更新 |
| **RabbitMQ** | 消息驱动。延迟交换机 `trade.delay.direct` 处理订单超时关闭；`pay.direct` 广播支付成功事件；消息体统一 Jackson JSON 序列化 |
| **Sentinel** | 流量防护。规则集中在 Nacos 共享配置中下发，业务代码零侵入 |
| **Seata** | 分布式事务协调，覆盖下单扣库存、支付记账等跨库操作 |

### 工程化

| 技术 | 用途 |
|---|---|
| JDK 11 / Maven | 编译与多模块构建 |
| Lombok | 消除样板代码 |
| Hutool 5.8.11 | 字符串、集合、JSON 等工具 |
| Logback | 日志输出，按服务名分目录落盘 |

## 核心链路

从下单到关单，是这套架构里最能说明问题的一条链路：

```mermaid
sequenceDiagram
    autonumber
    participant C as 客户端
    participant G as 网关
    participant T as trade-service
    participant I as item-service
    participant CA as cart-service
    participant P as pay-service
    participant MQ as RabbitMQ

    C->>G: POST /orders
    G->>G: 校验 JWT，注入 user-info
    G->>T: 转发请求
    T->>I: 查询商品、计算总价（Feign）
    T->>T: 写入订单与明细
    T->>CA: 清理已结算购物车（Feign）
    T->>I: 扣减库存（Feign）
    T->>MQ: 投递延迟消息（延迟交换机）
    T-->>C: 返回订单号
    Note over T,I: 以上处于同一个 @GlobalTransactional 事务内

    C->>G: POST /pay-orders
    G->>P: 创建支付单
    P->>MQ: pay.direct / pay.success
    MQ->>T: 支付成功 → 订单置为已支付

    MQ-->>T: 延迟到期，检查订单
    T->>P: 查询支付流水（Feign）
    alt 已支付
        T->>T: 补偿为已支付
    else 未支付
        T->>T: 关闭订单
        T->>I: 恢复库存
    end
```

## 数据模型

各服务独立建库，无跨库 JOIN。

| 数据库 | 核心表 |
|---|---|
| `foro-item` | `item`（商品：名称、价格、品牌、分类、库存、状态） |
| `foro-cart` | `cart`（用户、商品、数量、价格快照） |
| `foro-trade` | `order`、`order_detail`、`order_logistics` |
| `foro-pay` | `pay_order`（业务订单号、支付渠道、金额、状态） |
| `foro-user` | `user`、`address` |

> 数据来自课程原始导出 `hm-*.sql`，导入时已将库名由 `hm-` 替换为 `foro-`；各服务的 `foro.db.database` 配置项指向这些库。

订单状态：`1` 待支付、`2` 已支付、`5` 已关闭。

## 关键设计

**1. 网关统一鉴权与身份透传**
网关用公钥验签 JWT，解析出用户 ID 后写入 `user-info` 请求头，下游服务不再重复解析 Token；`foro-common` 的拦截器把该头部写入 `UserContext`（ThreadLocal），业务层直接读取当前用户。白名单（搜索、登录、商品详情、文档）在配置中维护，无需改代码。

**2. 路由表动态化**
路由不写死在 `application.yaml`，而是由 `DynamicRouteLoader` 监听 Nacos 的 `gateway-routes.json`，变更时增量重建 `RouteDefinition`，无需重启网关。

**3. 分布式事务**
下单涉及订单库、库存、购物车三处写入，用 Seata AT 模式的 `@GlobalTransactional` 包裹，任一环节失败整体回滚；本地单库操作则使用 `@Transactional` 即可，避免无谓的全局事务开销。

**4. 延迟队列关单，而非定时扫表**
订单创建后投递一条延迟消息，到期后回查支付流水：已支付则补偿状态，未支付则关单并恢复库存。相比定时任务全表扫描，时效性更好、数据库压力更小。当前延迟时长设为 10 秒便于演示，生产环境对应 30 分钟。

**5. 降级与容错**
Feign 客户端通过 `fallbackFactory` 提供降级实现，下游异常时返回兜底数据而不阻断主链路；商品、支付的降级逻辑各自独立。

**6. 统一契约**
`foro-api` 只放 Feign 接口与 DTO，服务间不暴露实体类；`foro-common` 提供 `R`、`PageDTO` 与全局异常处理，所有接口的错误码与响应结构保持一致。

## 快速开始

### 使用 Docker Compose 在本机启动

在 PowerShell 里从仓库根目录执行一次准备脚本。将 `-SqlSource` 改为包含五份 `hm-*.sql` 的课程资料目录。需要 Docker Desktop、Compose 和 JDK 提供的 `keytool`。

```powershell
.\deploy\prepare-local.ps1 -SqlSource 'D:\BaiduNetdiskDownload\Sprintcloud_Learn_Data\CloudLearn'
docker compose config --quiet
docker compose up -d --build --wait
docker compose ps
```

准备脚本只修改副本里的数据库名，生成 `deploy/mysql-init/foro-*.sql`，并在缺少本地凭据时生成 `.env` 和 `.secrets/foro.jks`。这些文件只在本机保留。用户库采用 `hm-user.sql`，因为它同时包含用户表和地址表。资料中的 `user.sql` 只包含用户表。`nacos.sql` 是供 Nacos 使用外部 MySQL 时导入的旧表结构和角色数据。本 Compose 使用 Nacos 单机内置存储，由 `nacos-init` 发布仓库的配置和路由，因此无需导入 `nacos.sql`。

启动后访问 [商城](http://localhost:18080)、[管理后台](http://localhost:18081) 或 [运营端](http://localhost:18082)。网关绑定在 `localhost:8080`，Nacos 控制台绑定在 `localhost:8848/nacos`，RabbitMQ 管理页绑定在 `localhost:15672`，Seata 控制台绑定在 `localhost:7099`。Compose 会启动 Seata Server，并启用业务服务中的 Seata 客户端。Sentinel 控制台没有部署。

首次部署时，MySQL 导入和 Nacos 配置发布可以并行。两者完成后才会启动业务服务，最后启动网关和 Nginx。可用 `docker compose logs mysql nacos-init` 查看初始化结果。课程 SQL 带有演示数据，限本地使用。MySQL、Nacos、RabbitMQ 的数据和 Java 服务的文件日志分别保存在命名卷中。Nginx 的配置与静态文件通过只读挂载提供。MySQL 已有卷不会自动重跑导入。`docker compose down` 会保留数据卷。再次拉起时会保留 Nacos 中现有的配置。确实要以仓库配置覆盖现有内容时，设置 `NACOS_REPLACE_CONFIGS=true` 后运行 `docker compose run --rm nacos-init`。

### 环境要求

| 组件 | 版本 |
|---|---|
| JDK | 11 |
| Maven | 3.6+ |
| MySQL | 8.0+ |
| RabbitMQ | 3.9+（需启用 `rabbitmq_delayed_message_exchange` 插件） |
| Nacos | 2.x |

### 启动步骤

**后端（`backend/`）**

1. **初始化数据库**：依次导入 `CloudLearn/hm-user.sql`、`hm-item.sql`、`hm-cart.sql`、`hm-trade.sql`、`hm-pay.sql`（导入时把库名 `hm-` 替换为 `foro-`），再执行 `backend/sql/00-seata-undo-log.sql` 补齐 Seata 的 `undo_log` 表。
   如果导入了原始演示数据，使用前请在本地为演示账号重设密码。
2. **配置 Nacos**：在 `DEFAULT_GROUP` 下建立共享配置（数据源、日志、Swagger、Sentinel、Feign、Seata、RabbitMQ 连接）与 `gateway-routes.json` 路由表。
3. **修改注册中心地址**：各服务 `bootstrap.yml` 中的 `spring.cloud.nacos.server-addr` 指向自己的 Nacos 实例。
4. **按顺序启动**：在 `backend/` 目录下执行 `mvn -pl foro-common,foro-api -am install` 后启动各服务，`foro-gateway` 最后启动；网关启动时会拉取已注册的服务列表。
5. **验证**：访问 `http://localhost:8080/doc.html` 查看聚合文档，或直接调用 `http://localhost:8080/search/list?key=手机`。

**本地凭据准备**

在启动服务前，从项目根目录运行以下 PowerShell 命令。`keytool` 会提示输入密码，请使用新密码，并让密钥条目的密码与密钥库一致。

```powershell
New-Item -ItemType Directory -Force .secrets | Out-Null
keytool -genkeypair -alias foro -keyalg RSA -keysize 2048 -validity 365 -storetype JKS -keystore .secrets/foro.jks -dname 'CN=Foro Local'
$env:FORO_JWT_KEYSTORE = ([Uri]::new((Resolve-Path .secrets/foro.jks).Path)).AbsoluteUri
$env:FORO_JWT_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'JWT 密钥库密码' -AsSecureString)).Password
$env:FORO_DB_PW = [System.Net.NetworkCredential]::new('', (Read-Host 'MySQL 密码' -AsSecureString)).Password
$env:RABBITMQ_USER = Read-Host 'RabbitMQ 用户名'
$env:RABBITMQ_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'RabbitMQ 密码' -AsSecureString)).Password
```

网关和用户服务需使用同一份密钥库和别名。替换密钥后，原 JWT 将无法通过校验，用户需要重新登录。业务服务从环境变量读取数据库密码，交易和支付服务还需 RabbitMQ 凭据。请将更新后的 `shared-jdbc.yaml`、`shared-amqp.yaml` 和 `shared-feign.yaml` 发布到实际使用的 Nacos，再重启相关服务。

在设置了变量的同一个终端启动应用。使用 IDEA 时，把变量配置到相应的运行配置中，并保持该配置为本地配置。`.env.example` 仅列出变量名，Spring Boot 直接启动时不会自动读取 `.env`。真实凭据、密钥库、数据库导出和本地配置应保存在 Git 忽略的路径中。

**前端（`front/`）**

1. 把 `front/nginx.conf` 复制到 nginx 的 `conf/` 目录，将其中的 `__FRONT_DIR__` 替换为 `front/` 的绝对路径（如 `D:/JavaWebCode/foro/front`）。
2. 启动 nginx，访问下列站点：

| 站点 | 地址 | 目录 |
|---|---|---|
| 商城前台 | `http://localhost:18080` | `front/portal` |
| 商品与用户管理 | `http://localhost:18081` | `front/admin` |
| 运营控制台 | `http://localhost:18082` | `front/console` |

3. 页面所有请求走 `/api/**`，由 nginx 去掉前缀转发到 `localhost:8080`（即网关），因此后端未启动时页面可以打开但数据为空。

> 网关的 JWT 密钥库随仓库提供（`foro-gateway/src/main/resources/foro.jks`），仅供本地演示使用；部署到生产环境请替换为自有密钥并通过环境变量注入口令。

## 商品搜索与索引同步

本地 Compose 会安装商品索引的 MySQL 表，并启动 Elasticsearch 8.19。商城的 `GET /search/list` 和 `POST /search/filters` 由 `item-service` 提供，后台编辑、商品详情和交易仍读 MySQL。搜索按标题分词匹配，支持品牌、分类、单边或双边价格范围及销量/价格排序。品牌和分类各返回最多 100 个选项。搜索列表每页最多 100 条，最多浏览前 10000 条匹配结果。

首次启动时，商品服务从 MySQL 批量构建上架商品索引，校验条数后挂载 `foro-items` 别名。索引尚未就绪或 Elasticsearch 请求失败时，列表和筛选回退到 MySQL，关键词按包含匹配，默认按更新时间排序。设置 `FORO_SEARCH_READ_ELASTICSEARCH=false` 并重新创建商品容器可以主动切回 MySQL，索引同步仍会继续。

商品增删改和上下架在同一事务中写入 `item_search_outbox`。发布任务在 RabbitMQ 确认且成功路由后记录发送时间。消费者回查商品当前状态，更新或移除索引文档；超出重试次数的消息进入 `foro.item.search.dead`。变更需要经过后台发布、消费和 ES 刷新才会出现在商城，结算价格和库存以 MySQL 为准。

Docker 构建环境访问 Maven Central 较慢时，可以为当前终端设置 `$env:FORO_MAVEN_MIRROR_URL = 'https://maven.aliyun.com/repository/public'` 再执行 Compose 构建。未设置时使用 Maven 默认仓库。

商品名称使用 IK 的 `ik_max_word` 分析器。Compose 构建 Elasticsearch 镜像时会安装与 Elasticsearch 同版本的 IK 插件。使用外部 Elasticsearch 时，需在服务端安装兼容的 IK 插件。

**重建索引**

从旧版升级时，先执行 `docker compose up -d --build --wait elasticsearch` 更新 Elasticsearch，再执行 `docker compose build item-service` 更新索引定义，接着运行下方命令重建索引并切换别名。已有索引会继续使用原分词规则，直到切换到新索引。

```powershell
docker compose run --rm --no-deps item-service --spring.main.web-application-type=none --spring.cloud.service-registry.auto-registration.enabled=false --foro.search.maintenance-mode=rebuild
```

商城在重建期间可以读取现有索引。请在商品后台低峰期运行，商品编辑和索引消费需要等待数据库锁，长时间等待的编辑请求可能超时。新索引的批量写入和条数校验成功后，使用一次原子操作切换别名。旧物理索引保留供核对。重建命令失败时可查看商品服务日志和 Elasticsearch 中的候选索引，再重新执行。

**重放失败消息**

修复 Elasticsearch 连接或索引故障后，运行以下命令。每次最多把 100 条死信重新写入 Outbox，写入成功才确认对应死信。商品服务会按正常流程重新发布并同步这些商品。

```powershell
docker compose run --rm --no-deps item-service --spring.main.web-application-type=none --spring.cloud.service-registry.auto-registration.enabled=false --foro.search.maintenance-mode=replay
```

直接运行 Java 服务时，搜索模块默认关闭。要启用它，先执行 `backend/sql/01-item-search.sql`，配置 RabbitMQ 和 Elasticsearch，再设置 `FORO_SEARCH_ENABLED=true` 与 `FORO_SEARCH_URL`。

## 目录结构

```
foro/
├── front/                        # 前端：三套静态站点 + shared 共享资源，无需构建
│   ├── shared/                   # 公共库（Vue/axios/Element/ECharts）、common.js、crud.js、主题与图标
│   ├── portal/                   # 商城前台：首页 / 搜索 / 购物车 / 下单 / 支付
│   ├── admin/                    # 商品与用户管理
│   ├── console/                  # 运营控制台（含 ECharts 看板）
│   ├── nginx.conf                # 三站点托管 + /shared + /api 反向代理
│   └── README.md
├── backend/                      # 后端微服务
│   ├── pom.xml                   # 聚合 POM，统一版本管理
│   ├── foro-gateway/             # 网关：鉴权、动态路由
│   ├── item-service/             # 商品与搜索服务（MySQL + Outbox + RabbitMQ + ES）
│   ├── cart-service/             # 购物车服务
│   ├── trade-service/            # 交易服务（延迟关单、支付回调）
│   ├── pay-service/              # 支付服务
│   ├── user-service/             # 用户与收货地址服务
│   ├── foro-api/                 # Feign 客户端 + DTO + 降级工厂 + 共享服务依赖
│   ├── foro-common/              # 自动装配（MVC/MyBatis/MQ/Json/JWT）、异常、拦截器、工具类
│   ├── nacos-config/             # Nacos 共享配置与网关路由表
│   └── sql/                      # Seata undo_log 与商品搜索 Outbox 建表脚本
├── deploy/                       # Docker Compose 辅助脚本与 nginx/中间件配置
├── compose.yaml
└── README.md
```

## 后续演进

- [x] 商品检索接入 Elasticsearch，支持分词、相关性排序、分类聚合和异步索引同步
- [ ] 引入 Redis 缓存商品详情与购物车热点数据，降低数据库读压力
- [ ] 支付服务对接真实渠道 SDK，补齐对账与退款流程
- [ ] 补充链路追踪（Micrometer Tracing）与统一监控看板
- [ ] 增加 Docker Compose / K8s 部署编排

---

如果这个项目对你有帮助，欢迎 Star。
