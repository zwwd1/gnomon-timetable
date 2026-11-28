# Gnomon 匿名在线统计

在此目录运行 `npx wrangler deploy`。Wrangler 按 `wrangler.toml` 创建 SQLite Durable Object。获得部署地址后，将 HTTPS origin 填进 `releases/remote-config.json` 的 `presenceBaseUrl`。

- `POST /api/v1/presence/heartbeat` 接收随机 UUID v4 会话标识、应用版本以及 `android` 平台标签。
- `GET /api/v1/presence/summary` 无需登录，只返回最近三分钟的会话数、UTC 当日活跃会话数和当前时间。客户端可在关闭匿名上报时读取。数字按会话计数，重启应用会生成新会话。
- 会话记录按小时清除超过一天未活动的条目。Worker 脚本只存会话字段和最近心跳时间。部署侧可按自己的 Cloudflare 日志政策配置请求日志。
- 客户端默认关闭心跳。公开配置只存经授权公开的赞赏昵称、记录和徽章码，应用在本机匹配徽章码。

[Cloudflare SQLite Durable Object 文档](https://developers.cloudflare.com/durable-objects/best-practices/access-durable-objects-storage/)
