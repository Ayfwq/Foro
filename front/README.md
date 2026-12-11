# front — 坊市 Foro 前端

三套静态站点加共享资源目录，无构建步骤，改完刷新页面即可生效。

| 目录 | 端口 | 入口 | 说明 |
|---|---|---|---|
| `shared/` | `/shared/*` | — | 公共依赖（Vue / axios / Element UI / ECharts）、`common.js`、`crud.js`、公共主题与图标 |
| `portal/` | 18080 | `index.html` | 商城前台：首页、搜索、购物车、确认订单、支付、支付结果、登录 |
| `admin/` | 18081 | `items.html` | 商品管理、用户管理 |
| `console/` | 18082 | `index.html` | 运营控制台，含 ECharts 看板与权限管理 |

## 启动

1. 复制 `nginx.conf` 到 nginx 的 `conf/` 目录，将 `__FRONT_DIR__` 替换为 `front/` 绝对路径；
2. 启动 nginx，访问 `http://localhost:18080`；`/api/*` 反向代理至网关 `localhost:8080`。
