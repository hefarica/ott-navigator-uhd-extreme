package com.hfrc.ottnavigator.uhdextreme.module.lua

import org.luaj.vm2.Globals
import org.luaj.vm2.LuaValue
import org.luaj.vm2.compiler.LuaC
import java.security.MessageDigest

/** Separate from the mpv host. Only the packaged policy with the pinned digest may
 * be compiled. No standard libraries, Java bridge, filesystem or network functions. */
class LiveLuaPolicy(bytes: ByteArray) {
    private val guard = LuaWatchdog()
    private val policy: LuaValue
    init {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        require(digest == "df8a13c9b9c070624fe3a94b56de34f4a4854eb2d86b77d7d85c82b56b9b2037")
        val globals = Globals()
        LuaC.install(globals)
        policy = globals.load(String(bytes,Charsets.UTF_8),"live-qoe")
    }
    fun evaluate(reserveMs: Int, targetMs: Int, lossMsPerSecond: Int, kbps: Int,
                 minimumKbps: Int, silentMs: Int, floorPct: Int, restoredPct: Int,
                 horizonMs: Int, previous: Int, lowSamples: Int, loading: Boolean): Int {
        require(targetMs > 0 && horizonMs > 0)
        val args = intArrayOf(reserveMs,targetMs,lossMsPerSecond,kbps,minimumKbps,silentMs,
            floorPct,restoredPct,horizonMs,previous,lowSamples,if(loading) 1 else 0)
        var code = -1
        val result = guard.measure("live-qoe") {
            code = policy.invoke(LuaValue.varargsOf(Array<LuaValue>(args.size) {
                LuaValue.valueOf(args[it])
            })).arg1().checkint()
        }
        check(result is WatchdogResult.Ok && code in 0..4)
        return code
    }
}
