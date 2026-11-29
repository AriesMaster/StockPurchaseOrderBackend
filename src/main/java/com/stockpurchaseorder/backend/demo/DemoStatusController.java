package com.stockpurchaseorder.backend.demo;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
@RestController
@Profile("demo")
public class DemoStatusController {
    @GetMapping("/api/demo/status")
    public ResponseEntity<Map<String,String>> status(){
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("mode","read-only-demo"));
    }
}
