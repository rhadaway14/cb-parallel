package com.example.criteria.api;

import com.example.criteria.core.CriteriaService;
import com.example.criteria.model.CriteriaRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.concurrent.TimeUnit;

@RestController
@RequestMapping("/demo")
public class CriteriaController {
  private final CriteriaService svc;
  public CriteriaController(CriteriaService svc) { this.svc = svc; }

  @PostMapping("/seed")
  public ResponseEntity<Map<String,Object>> seed(@RequestParam(name = "count", defaultValue = "10000") int count) {
    return ResponseEntity.ok(svc.seed(count));
  }

  @GetMapping("/seed/query")
  public ResponseEntity<String> seedQuery(@RequestParam(name = "count", defaultValue = "10000") int count) {
    return ResponseEntity.ok(svc.seedStatement(count));
  }

  @PostMapping("/run-criteria")
  public ResponseEntity<Map<String,Object>> runCriteria(@RequestBody CriteriaRequest body) {
    long httpStart = System.nanoTime();
    Map<String,Object> res = svc.runCriteriaParallel(body);
    long httpMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - httpStart);
    // attach http wall-clock timing
    ((Map<String,Object>)res.get("timing")).put("httpDurationMs", httpMs);
    return ResponseEntity.ok(res);
  }
}
