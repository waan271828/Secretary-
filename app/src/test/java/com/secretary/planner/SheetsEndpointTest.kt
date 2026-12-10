package com.secretary.planner
import org.junit.Test
import org.junit.Assert.*
class SheetsEndpointTest {
    @Test fun onlyGoogleDeploymentUrlsAreAccepted(){
        assertTrue(validSheetsEndpoint("https://script.google.com/macros/s/abc_123/exec"))
        listOf("http://script.google.com/macros/s/abc/exec","https://script.google.com.evil.example/macros/s/abc/exec","https://script.google.com/macros/s/abc/exec?token=x","https://script.google.com/macros/s/abc/dev","https://evil@script.google.com/macros/s/abc/exec").forEach{assertFalse(validSheetsEndpoint(it))}
    }
}
