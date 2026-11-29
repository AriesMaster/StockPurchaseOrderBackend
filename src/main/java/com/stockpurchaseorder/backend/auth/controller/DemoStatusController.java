package com.stockpurchaseorder.backend.auth.controller;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
public class DemoStatusController {
    @Value("${stockflow.demo.enabled:false}") private boolean enabled;
    @GetMapping("/api/demo/status")
    public ResponseEntity<Map<String,Boolean>> status(){
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("enabled",enabled));
    }
}
