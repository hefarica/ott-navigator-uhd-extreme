package com.hfrc.ottnavigator.uhdextreme.net

/** Published as a single immutable snapshot. Cannot supply identity, routing or Range. */
object ReglasHttp {
    class Preferencia(val timeout: Int, val retries: Int, val identity: Boolean,
                      val accept: String?, val language: String?)
    @Volatile var current: Map<Resource,Preferencia> = emptyMap()
    fun headers(resource: Resource, base: Map<String,String>): Map<String,String> {
        val r = current[resource] ?: return base
        val result = base.toMutableMap()
        if (!r.accept.isNullOrEmpty()) result["Accept"] = r.accept
        if (resource == Resource.API && !r.language.isNullOrEmpty()) result["Accept-Language"] = r.language
        if (r.identity || resource == Resource.MEDIA) result["Accept-Encoding"] = "identity"
        return result
    }
}
