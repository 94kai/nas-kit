# 临时问答

`@local/dsh-quick-chat` 是独立的 DSH Web 插件。点击侧栏顶部的「新建会话」，或使用 DSH 原生「新建会话」快捷键（macOS Web 默认 **⌘⌥N**），就在固定工作区打开全新的会话，不复用未发送的空白草稿。要在某个项目里新建，点该工作区行上的「＋」。会话照常保存，不是无痕模式。

## 安装

1. 在 DSH **宿主**上准备目录，默认执行 `mkdir -p "$HOME/chat"`。无需提前在 DSH 登记工作区。
2. 在 **插件 → 添加插件** 填入本目录的绝对路径（`…/nas-kit/dsh-plugin/plugins/quick-chat`）。本插件无需构建，不随 Pocket Kit 安装。
3. 刷新 DSH Web 页面。可在 **设置 → 通用 → 编辑快捷键** 查看或修改原生「新建会话」键位。

## 修改目标

在该实例的 profile 补丁（`$DSH_HOME/profiles/<profile>/cordis.patch.yml`）中添加或更新同 ID 的覆盖，然后刷新 Web 页面；若实例没有应用配置热更新，先按插件页提示重载。

```yaml
- id: dsh-quick-chat
  name: '@local/dsh-quick-chat'
  config:
    workspacePath: '~/chat'
```

`workspacePath` 支持宿主上的绝对路径或 `~/` 开头的路径；`~` 指 DSH 进程用户的主目录，不是浏览器所在机器。目标必须是已存在的目录：不存在或无权限时会提示失败，不会回退到当前项目。

## 实现边界

宿主只把配置路径传到 Web 客户端，不创建目录、不添加 HTTP 接口。客户端挂接 `uiWorkspace.startSession` 的无目标入口，通过内置接口登记目标并创建、打开会话，不改 DSH 安装文件，也不注册额外快捷键。禁用时撤销挂接，不会删除工作区、目录或历史。

1.0.1 核对了 DSH `0.3.0-rc.1` 的侧栏、快捷键、导航和会话服务契约；无目标调用和带目标调用仍可区分。浏览器交互未验收。
