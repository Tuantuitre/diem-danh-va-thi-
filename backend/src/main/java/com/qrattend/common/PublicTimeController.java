package com.qrattend.common;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/public")
public class PublicTimeController {

    @GetMapping("/time")
    public Map<String, String> getServerTime() {
        return Map.of("serverNow", TimeUtil.formatIso(TimeUtil.now()));
    }
}
