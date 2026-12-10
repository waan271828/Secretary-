package com.secretary.planner
import org.junit.Test
import org.junit.Assert.*
class ChatNetworkTest{
    @Test fun identifiesDnsWithoutLeakingRawException(){
        val detail=networkDiagnostic("Authorization code exchange","auth.openai.com",java.net.UnknownHostException("secret-value"))
        assertTrue(detail.contains("auth.openai.com"))
        assertTrue(detail.contains("DNS resolution failed"))
        assertFalse(detail.contains("secret-value"))
    }
    @Test fun distinguishesTls(){
        assertTrue(networkDiagnostic("Signing keys","auth.openai.com",javax.net.ssl.SSLException("private")).contains("TLS"))
    }
}
