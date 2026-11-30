package com.phonebridge.core.network

import org.json.JSONObject
import java.util.UUID

object Proto {
    fun frame(type: String, payload: JSONObject = JSONObject(), id: String = UUID.randomUUID().toString(), re: Boolean = false): String =
        JSONObject().put("v", 1).put("id", id).put("type", type)
            .put("ts", System.currentTimeMillis()).put("re", re).put("payload", payload).toString()
}
