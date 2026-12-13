package com.hfrc.ottnavigator.uhdextreme.module.lua

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class LiveLuaPolicyTest {
    private val script = File("src/main/assets/live-qoe.lua").readBytes()
    @Test fun theRealScriptAnticipatesAndHoldsUntilRecovery() {
        val lua = LiveLuaPolicy(script)
        fun at(ms:Int,loss:Int=0,rate:Int=12000,age:Int=0,last:Int=0,n:Int=0,load:Boolean=true) =
            lua.evaluate(ms,27000,loss,rate,6500,age,30,80,12000,last,n,load)
        assertEquals(0,at(27000))
        assertEquals(1,at(24500))
        assertEquals(2,at(18500,900,600,700,1,1))
        assertEquals(3,at(15000,900,200,1400,2,2))
        assertEquals(4,at(6500,990,0,2300,3,4))
        assertEquals(2,at(19000,0,12000,0,3))
        assertEquals(1,at(24000,0,12000,0,2))
        assertEquals(0,at(27000,0,15000,0,1))
        assertTrue(at(5000,950,0,4000,3,8,false) < 3)
    }
    @Test(expected = IllegalArgumentException::class) fun neverRunUntrustedOrAlteredCode() {
        LiveLuaPolicy(script + " ".toByteArray())
    }
}
