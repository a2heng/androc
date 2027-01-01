package com.a2heng.androc.ui.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * 调试快照：给 app 模块的本机调试 HTTP 服务用（只编译进 debug variant）。
 *
 * 只读状态、不携带密码；服务监听 127.0.0.1，外部通过
 * `adb forward tcp:42010 tcp:42010` 访问。
 * 这里输出完整内容（不截断 messages / parts），并可把请求转发到当前
 * opencode 服务端的完整 `/api/...` 接口。
 */
object DebugState {
    @Volatile
    var model: AppModel? = null
        private set

    fun attach(m: AppModel) {
        model = m
    }

    /** 当前连接的 opencode 服务端地址与密码（只给 DebugApi 转发请求用）。 */
    fun backendBase(): String = model?.serverUrl.orEmpty()
    fun backendPassword(): String = model?.password.orEmpty()

    private fun sessionJson(s: SessionInfo): JSONObject = JSONObject()
        .put("id", s.id)
        .put("parentID", s.parentID)
        .put("title", s.title)
        .put("shortTitle", s.shortTitle)
        .put("projectID", s.projectID)
        .put("directory", s.directory)
        .put("agent", s.agent)
        .put("model", s.model?.let { "${it.providerID}/${it.id}" } ?: JSONObject.NULL)
        .put("cost", s.cost)
        .put("created", s.created)
        .put("updated", s.updated)
        .put("busy", s.busy)
        .put("outcome", s.outcome ?: JSONObject.NULL)
        .put("revertMessageID", s.revertMessageID)
        .put("archivedAt", s.archivedAt ?: JSONObject.NULL)

    private fun partJson(part: Part): JSONObject {
        val o = JSONObject()
        when (part) {
            is Part.Text -> {
                o.put("type", "text")
                o.put("text", part.text)
            }
            is Part.Reasoning -> {
                o.put("type", "reasoning")
                o.put("text", part.text)
            }
            is Part.Tool -> {
                o.put("type", "tool")
                o.put("toolID", part.toolID)
                o.put("name", part.name)
                o.put("status", part.status)
                o.put("input", part.input)
                o.put("output", part.output)
                o.put("error", part.error)
                o.put("diff", part.diff)
                o.put("payload", part.payload)
                o.put("exitCode", part.exitCode ?: JSONObject.NULL)
                o.put("truncated", part.truncated)
                o.put("shellID", part.shellID)
                o.put("shellStatus", part.shellStatus)
                o.put("images", JSONArray().apply { part.images.forEach { put(it) } })
            }
        }
        return o
    }

    private fun messageJson(msg: Msg): JSONObject = JSONObject()
        .put("id", msg.id)
        .put("role", msg.role)
        .put("created", msg.created)
        .put("text", msg.text)
        .put("agent", msg.agent)
        .put("finish", msg.finish ?: JSONObject.NULL)
        .put("error", msg.error ?: JSONObject.NULL)
        .put("cost", msg.cost)
        .put("model", msg.model?.let { "${it.providerID}/${it.id}" } ?: JSONObject.NULL)
        .put("images", JSONArray().apply { msg.images.forEach { put(it) } })
        .put("parts", JSONArray().apply { msg.parts.forEach { put(partJson(it)) } })

    fun snapshot(pretty: Boolean = true): String {
        val m = model ?: return JSONObject().put("model", JSONObject.NULL).toString()
        val root = JSONObject()
        root.put("serverUrl", m.serverUrl)
        root.put("connected", m.connected)
        root.put("connecting", m.connecting)
        root.put("connectionError", m.connectionError ?: JSONObject.NULL)
        root.put("serverVersion", m.serverVersion)
        root.put("localGitActive", m.localGitActive)
        root.put("detailLevel", m.detailLevel)
        root.put("homeDir", m.homeDir)
        root.put("filesHome", m.filesHome)
        m.current?.let { cur ->
            root.put("session", sessionJson(cur))
        }
        root.put(
            "git",
            JSONObject()
                .put("directory", m.gitDirectory ?: JSONObject.NULL)
                .put("provider", m.gitInfo.provider)
                .put("branch", m.gitInfo.branch.current)
                .put("mode", m.gitMode)
                .put("loading", m.gitLoading)
                .put("error", m.gitError ?: JSONObject.NULL)
                .put("diagnostic", m.gitDiagnostic ?: JSONObject.NULL)
                .put(
                    "status",
                    JSONArray().apply {
                        m.gitStatus.forEach { s ->
                            put(
                                JSONObject()
                                    .put("file", s.file)
                                    .put("status", s.status)
                                    .put("add", s.additions)
                                    .put("del", s.deletions),
                            )
                        }
                    },
                )
                .put(
                    "diffFiles",
                    JSONArray().apply {
                        m.gitDiffFiles.forEach { d ->
                            put(
                                JSONObject()
                                    .put("file", d.file)
                                    .put("status", d.status)
                                    .put("add", d.additions)
                                    .put("del", d.deletions)
                                    .put("patchLen", d.patch.length)
                                    .put("patch", d.patch),
                            )
                        }
                    },
                ),
        )
        root.put(
            "fs",
            JSONObject()
                .put("dir", m.fsDir)
                .put("base", m.fsBase())
                .put("reverse", m.filesReverseOrder)
                .put("loading", m.fsLoading)
                .put("error", m.fsError ?: JSONObject.NULL)
                .put(
                    "entries",
                    JSONArray().apply {
                        m.fsEntries.forEach { e ->
                            put(
                                JSONObject()
                                    .put("path", e.path)
                                    .put("type", e.type)
                                    .put("size", e.size ?: JSONObject.NULL)
                                    .put("mtime", e.mtime ?: JSONObject.NULL),
                            )
                        }
                    },
                ),
        )
        root.put(
            "downloads",
            JSONArray().apply {
                m.downloads.forEach { d ->
                    put(
                        JSONObject()
                            .put("id", d.id)
                            .put("name", d.name)
                            .put("sourcePath", d.sourcePath)
                            .put("localPath", d.localPath)
                            .put("downloadedBytes", d.downloadedBytes)
                            .put("totalBytes", d.totalBytes)
                            .put("status", d.status.name)
                            .put("error", d.error),
                    )
                }
            },
        )
        root.put(
            "shells",
            JSONArray().apply {
                m.shells.forEach { s ->
                    put(
                        JSONObject()
                            .put("id", s.id)
                            .put("command", s.command)
                            .put("status", s.status)
                            .put("sessionID", s.sessionID)
                            .put("started", s.started)
                            .put("completed", s.completed)
                            .put("exit", s.exit ?: JSONObject.NULL)
                            .put("signal", s.signal),
                    )
                }
            },
        )
        m.goal?.let { g ->
            root.put(
                "goal",
                JSONObject()
                    .put("id", g.id)
                    .put("objective", g.objective)
                    .put("status", g.status)
                    .put("reason", g.reason)
                    .put("rounds", g.rounds)
                    .put("maxRounds", g.maxRounds)
                    .put("updatedAt", g.updatedAt),
            )
        }
        root.put(
            "sessions",
            JSONArray().apply {
                m.sessions.forEach { put(sessionJson(it)) }
            },
        )
        root.put(
            "messages",
            JSONArray().apply {
                m.messages.forEach { put(messageJson(it)) }
            },
        )
        return if (pretty) root.toString(2) else root.toString()
    }
}
