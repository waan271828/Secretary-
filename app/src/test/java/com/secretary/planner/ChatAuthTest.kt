package com.secretary.planner

import org.junit.Test
import org.junit.Assert.*
import org.json.JSONObject
import org.json.JSONArray
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.interfaces.RSAPublicKey

class ChatAuthTest{
    @Test fun pkceMatchesRfc7636(){
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",pkceChallenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"))
    }
    @Test fun callbackChecksStateAndRegistration(){
        val accepted=parseAuthCallback("/auth/callback?state=abc&code=code&client_id=oaiapp_test","abc",null)
        assertEquals("oaiapp_test",accepted.clientId)
        assertTrue(runCatching{parseAuthCallback("/auth/callback?state=wrong&code=code&client_id=oaiapp_test","abc",null)}.isFailure)
        assertTrue(runCatching{parseAuthCallback("/auth/callback?state=abc&code=code&client_id=oaiapp_other","abc","oaiapp_test")}.isFailure)
        assertTrue(runCatching{parseAuthCallback("/auth/callback?state=abc&state=abc&code=code&client_id=oaiapp_test","abc",null)}.isFailure)
    }
    @Test fun signatureAndNonceAreRequired(){
        val pair=KeyPairGenerator.getInstance("RSA").apply{initialize(2048)}.generateKeyPair()
        val key=pair.public as RSAPublicKey
        val jwks=JSONObject().put("keys",JSONArray().put(JSONObject().put("kid","test").put("kty","RSA").put("n",b64url(key.modulus.toByteArray())).put("e",b64url(key.publicExponent.toByteArray()))))
        val header=b64url(JSONObject().put("alg","RS256").put("kid","test").toString().toByteArray())
        val payload=b64url(JSONObject().put("iss","https://auth.openai.com").put("aud","oaiapp_test").put("sub","user").put("iat",1000).put("exp",2000).put("nonce","nonce").toString().toByteArray())
        val data="$header.$payload"
        val signature=Signature.getInstance("SHA256withRSA").apply{initSign(pair.private);update(data.toByteArray())}.sign()
        val jwt=data+"."+b64url(signature)
        assertEquals("user",verifyIdentity(jwt,"oaiapp_test","nonce","",jwks,1500).getString("sub"))
        assertTrue(runCatching{verifyIdentity(jwt,"oaiapp_test","wrong","",jwks,1500)}.isFailure)
        assertTrue(runCatching{verifyIdentity(jwt,"oaiapp_test","nonce","",jwks,2500)}.isFailure)
        assertTrue(runCatching{verifyIdentity(data+"."+b64url(ByteArray(signature.size)),"oaiapp_test","nonce","",jwks,1500)}.isFailure)
    }
}
