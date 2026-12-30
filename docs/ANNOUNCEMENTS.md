# 轻量公告

公告使用仓库根目录的静态 `announcements.json`，不依赖自建服务器。应用启动时（15 分钟冷却）或用户手动刷新时读取：

`https://raw.githubusercontent.com/Kouseki224/PetitDiary/main/announcements.json`

仓库为 Private 时该地址不可匿名访问，应用会静默回退到本地缓存；仓库 Public 后生效。

## 字段

```json
{
  "schemaVersion": 1,
  "items": [
    {
      "id": "2026-12-open-source",
      "revision": 1,
      "title": "种星日记 1.1.0 开源啦",
      "summary": "一句话摘要",
      "body": "正文，可包含换行",
      "severity": "info",
      "pinned": true,
      "popup": true,
      "publishedAt": "2026-12-30T00:00:00+08:00",
      "expiresAt": null,
      "actionLabel": "查看项目主页",
      "actionUrl": "https://github.com/Kouseki224/PetitDiary"
    }
  ]
}
```

- `id`：唯一标识；修改内容时请递增 `revision`，已读状态按 `id@revision` 记录；
- `severity`：`info` / `warning` / `critical`；
- `popup`：`true` 时首次启动最多自动弹 1 条未确认公告；
- `publishedAt` / `expiresAt`：ISO-8601 时间；未来发布或已过期不会展示；
- `actionUrl`：仅允许 `https://`；非 GitHub 域名会二次确认后再打开；
- 公告最多展示 30 条，已读/弹窗确认只保存在本机 SharedPreferences。

## 发布与缓存

1. 编辑仓库根目录 `announcements.json`；
2. 提交到 `main`；仓库公开后应用可从 raw 地址读取；
3. 应用获取失败时保留上次成功缓存；无缓存时设置页显示获取失败提示，不影响主功能；
4. 设置页「最新公告」显示未读数，公告中心支持手动刷新和一键阅读；
5. 公告内容不得包含用户个人数据或误导性承诺。
