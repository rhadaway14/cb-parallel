package com.example.criteria.core;

import com.couchbase.client.java.Cluster;
import com.couchbase.client.java.Scope;
import com.couchbase.client.java.json.JsonObject;
import com.couchbase.client.java.query.QueryOptions;
import com.couchbase.client.java.query.QueryResult;
import com.example.criteria.model.CriteriaRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;

@Service
public class CriteriaService {
  private static final Logger log = LoggerFactory.getLogger(CriteriaService.class);

  private final Cluster cluster;
  private final Scope scope;

  public CriteriaService(Cluster cluster, Scope scope) {
    this.cluster = cluster;
    this.scope = scope;
  }

  // ---------------- Seed helpers ----------------
  public Map<String, Object> seed(int count) {
    String stmt = seedStatement(count);
    long t0 = System.nanoTime();
    cluster.query(stmt, QueryOptions.queryOptions().adhoc(true).timeout(Duration.ofSeconds(60)));
    long ms = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - t0);
    return mapOf("inserted", count, "tookMs", ms);
  }

  public String seedStatement(int count) {
    return "INSERT INTO `CITI`.`cde`.`info` (KEY k, VALUE v)\n" +
            "SELECT\n" +
            "  \"ACC\" || LPAD(TOSTRING(i), 7, \"0\") AS k,\n" +
            "  {\n" +
            "    \"TS_CUST_ACCT_ID\": \"ACC\" || LPAD(TOSTRING(i), 7, \"0\"),\n" +
            "    \"TS_CUST_FIRST_NM\": CASE WHEN i % 2 = 0 THEN \"JANE\" ELSE \"JOHN\" END,\n" +
            "    \"TS_CUST_LAST_NM\":  CASE WHEN i % 3 = 0 THEN \"DOE\"  ELSE \"SMITH\" END,\n" +
            "    \"TS_CUST_BIRTH_DT\": \"1980-01-01\",\n" +
            "    \"TS_CUST_EMAIL_ADDR_TXT\": \"demo@example.com\",\n" +
            "    \"TS_CUST_PHONE_NBR\": \"555-000-0000\",\n" +
            "    \"TS_CUST_CITY_NM\": \"CITY\",\n" +
            "    \"TS_CUST_POSTAL_CD\": \"12345\",\n" +
            "    \"TS_CUST_ATTR35_DT\": \"2024-01-01\",\n" +
            "    \"TS_CUST_STREET_LINE_1_TXT\": \"123 MAIN ST\",\n" +
            "    \"TS_CUST_STREET_LINE_2_TXT\": \"APT 1\",\n" +
            "    \"createdAt\": NOW_STR()\n" +
            "  } AS v\n" +
            "FROM ARRAY_RANGE(0, " + count + ") AS i;\n";
  }

  // ---------------- Criteria in parallel ----------------
  public Map<String, Object> runCriteriaParallel(CriteriaRequest req) {

    log.info("REQ first='{}' last='{}' email='{}' birth='{}' phone='{}' city='{}' s1='{}' s2='{}' postal='{}' acct='{}'",
            req.getTS_CUST_FIRST_NM(), req.getTS_CUST_LAST_NM(), req.getTS_CUST_EMAIL_ADDR_TXT(),
            req.getTS_CUST_BIRTH_DT(), req.getTS_CUST_PHONE_NBR(), req.getTS_CUST_CITY_NM(),
            req.getTS_CUST_STREET_LINE_1_TXT(), req.getTS_CUST_STREET_LINE_2_TXT(),
            req.getTS_CUST_POSTAL_CD(), req.getTS_CUST_ACCT_ID());

    List<CriteriaSpec> specs = buildCriteriaSpecs(req);

    ExecutorService pool = Executors.newThreadPerTaskExecutor(Thread.ofVirtual().factory());

    Instant started = Instant.now();
    long t0 = System.nanoTime();

    List<CompletableFuture<CriteriaResult>> futures = new ArrayList<>(specs.size());
    for (CriteriaSpec spec : specs) {
      futures.add(CompletableFuture.supplyAsync(() -> execute(spec), pool));
    }
    CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new)).join();

    long serviceMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - t0);
    Instant finished = Instant.now();


    List<Map<String, Object>> perCriteria = futures.stream()
            .map(CompletableFuture::join)
            .sorted(Comparator.comparingInt(r -> r.criteria))
            .map(r -> {
              Map<String, Object> m = mapOf(
                      "criteria", r.criteria,
                      "status", (r.error != null ? ("skipped".equals(r.error) ? "skipped" : "error") : "ok"),
                      "rows", r.rows,
                      "tookMs", r.tookMs
              );
              if (r.error != null) m.put("error", r.error);
              return m;
            })
            .collect(Collectors.toList());

    CriteriaDecision dec = decide(futures);

    Map<String, Object> timing = mapOf(
            "parallel", true,
            "executor", "virtual-threads",
            "criteriaLaunched", specs.size(),
            "startedAt", started.toString(),
            "finishedAt", finished.toString(),
            "serviceDurationMs", serviceMs,
            // controller will set this after service returns
            "httpDurationMs", 0
    );

    Map<String, Object> summary = mapOf(
            "criteria", dec.criteria != null ? dec.criteria : "fail"
    );
    if (dec.document != null) {
      summary.put("documentPreviewKeys", dec.document.getNames());
    }

    Map<String, Object> out = new LinkedHashMap<>();
    out.put("summary", summary);
    out.put("timing", timing);
    out.put("perCriteria", perCriteria);
    if (dec.document != null) out.put("document", dec.document);
    return out;
  }

  private CriteriaDecision decide(List<CompletableFuture<CriteriaResult>> futures) {
    Map<Integer, CriteriaResult> by = futures.stream()
            .map(CompletableFuture::join)
            .collect(Collectors.toMap(r -> r.criteria, r -> r));

    java.util.function.Function<CriteriaResult, JsonObject> firstDoc =
            r -> (r.docs != null && !r.docs.isEmpty()) ? r.docs.get(0) : null;

    // For 1..4: any rows means satisfied (return first/most recent doc for logging/preview)
    for (int c : new int[]{1, 2, 3, 4}) {
      CriteriaResult r = by.get(c);
      if (r != null && r.rows >= 1) return new CriteriaDecision(c, firstDoc.apply(r));
    }

    // 5 vs 6
    CriteriaResult c5 = by.get(5);
    if (c5 != null && c5.rows == 1) return new CriteriaDecision(5, firstDoc.apply(c5));
    CriteriaResult c6 = by.get(6);
    if (c6 != null && c6.rows > 1) return new CriteriaDecision(6, firstDoc.apply(c6));

    // 7 vs 8
    CriteriaResult c7 = by.get(7);
    if (c7 != null && c7.rows == 1) return new CriteriaDecision(7, firstDoc.apply(c7));
    CriteriaResult c8 = by.get(8);
    if (c8 != null && c8.rows > 1) return new CriteriaDecision(8, firstDoc.apply(c8));

    // 9 vs 10
    CriteriaResult c9 = by.get(9);
    if (c9 != null && c9.rows == 1) return new CriteriaDecision(9, firstDoc.apply(c9));
    CriteriaResult c10 = by.get(10);
    if (c10 != null && c10.rows > 1) return new CriteriaDecision(10, firstDoc.apply(c10));

    return new CriteriaDecision(null, null);
  }

  private static String nz(String s) { return s == null ? "" : s.trim(); }
  private static boolean has(String s) { return s != null && !s.trim().isEmpty(); }

  private List<CriteriaSpec> buildCriteriaSpecs(CriteriaRequest req) {
    String acct = nz(req.getTS_CUST_ACCT_ID());
    String first = nz(req.getTS_CUST_FIRST_NM());
    String last = nz(req.getTS_CUST_LAST_NM());
    String birth = nz(req.getTS_CUST_BIRTH_DT());
    String email = nz(req.getTS_CUST_EMAIL_ADDR_TXT());
    String phone = nz(req.getTS_CUST_PHONE_NBR());
    String city = nz(req.getTS_CUST_CITY_NM());
    String s1 = nz(req.getTS_CUST_STREET_LINE_1_TXT());
    String s2 = nz(req.getTS_CUST_STREET_LINE_2_TXT());
    String postal = nz(req.getTS_CUST_POSTAL_CD());

    List<CriteriaSpec> out = new ArrayList<>();
    String orderRecent = " ORDER BY IFMISSINGORNULL(d.TS_CUST_ATTR35_DT, \"0000-01-01\") DESC, META(d).cas DESC ";
    String prefixEq = "(SUBSTR(UPPER(d.%s), 0, LEAST(9, LENGTH($%s), LENGTH(d.%s))) = SUBSTR(UPPER($%s), 0, LEAST(9, LENGTH($%s), LENGTH(d.%s))))";

    // --- Criteria 1..4 require provided (valid) account id ---
    if (has(first) && has(last) && has(acct) && has(birth)) {
      String s = "SELECT d.* FROM `info` AS d WHERE d.TS_CUST_FIRST_NM = $first AND d.TS_CUST_LAST_NM = $last AND d.TS_CUST_ACCT_ID = $acct AND d.TS_CUST_BIRTH_DT = $birth"
              + orderRecent + "LIMIT 5";
      out.add(new CriteriaSpec(1, s, JsonObject.create().put("first", first).put("last", last).put("acct", acct).put("birth", birth)));
    } else out.add(CriteriaSpec.skip(1));

    if (has(first) && has(acct) && has(email) && has(birth) && has(last)) {
      String s = "SELECT d.* FROM `info` AS d WHERE d.TS_CUST_FIRST_NM = $first AND d.TS_CUST_ACCT_ID = $acct AND d.TS_CUST_EMAIL_ADDR_TXT = $email AND d.TS_CUST_BIRTH_DT = $birth AND (d.TS_CUST_LAST_NM IS MISSING OR d.TS_CUST_LAST_NM != $last)"
              + orderRecent + "LIMIT 5";
      out.add(new CriteriaSpec(2, s, JsonObject.create().put("first", first).put("acct", acct).put("email", email).put("birth", birth).put("last", last)));
    } else out.add(CriteriaSpec.skip(2));

    if (has(first) && has(acct) && has(phone) && has(birth) && has(last)) {
      String s = "SELECT d.* FROM `info` AS d WHERE d.TS_CUST_FIRST_NM = $first AND d.TS_CUST_ACCT_ID = $acct AND d.TS_CUST_PHONE_NBR = $phone AND d.TS_CUST_BIRTH_DT = $birth AND (d.TS_CUST_LAST_NM IS MISSING OR d.TS_CUST_LAST_NM != $last)"
              + orderRecent + "LIMIT 5";
      out.add(new CriteriaSpec(3, s, JsonObject.create().put("first", first).put("acct", acct).put("phone", phone).put("birth", birth).put("last", last)));
    } else out.add(CriteriaSpec.skip(3));

    if (has(first) && has(acct) && has(city) && has(birth) && has(last) && has(s1) && has(s2)) {
      String s = "SELECT d.* FROM `info` AS d WHERE d.TS_CUST_FIRST_NM = $first AND d.TS_CUST_ACCT_ID = $acct AND d.TS_CUST_CITY_NM = $city AND d.TS_CUST_BIRTH_DT = $birth " +
              "AND " + String.format(prefixEq, "TS_CUST_STREET_LINE_1_TXT", "s1", "TS_CUST_STREET_LINE_1_TXT", "s1", "s1", "TS_CUST_STREET_LINE_1_TXT") + " " +
              "AND " + String.format(prefixEq, "TS_CUST_STREET_LINE_2_TXT", "s2", "TS_CUST_STREET_LINE_2_TXT", "s2", "s2", "TS_CUST_STREET_LINE_2_TXT") + " " +
              "AND (d.TS_CUST_LAST_NM IS MISSING OR d.TS_CUST_LAST_NM != $last)" +
              orderRecent + "LIMIT 5";
      out.add(new CriteriaSpec(4, s, JsonObject.create().put("first", first).put("acct", acct).put("city", city).put("birth", birth).put("last", last).put("s1", s1).put("s2", s2)));
    } else out.add(CriteriaSpec.skip(4));

    // --- For 5..10, account id may be invalid OR missing (NULL) ---
    String acctMismatch = "(d.TS_CUST_ACCT_ID IS MISSING OR $acct IS NULL OR d.TS_CUST_ACCT_ID != $acct)";

    // 5: first,last,email,birth AND acct invalid/missing -> single record
    if (has(first) && has(last) && has(email) && has(birth)) {
      String s = "SELECT d.* FROM `info` AS d WHERE d.TS_CUST_FIRST_NM = $first AND d.TS_CUST_LAST_NM = $last AND d.TS_CUST_EMAIL_ADDR_TXT = $email AND d.TS_CUST_BIRTH_DT = $birth AND " + acctMismatch +
              orderRecent + "LIMIT 50";
      out.add(new CriteriaSpec(5, s, JsonObject.create().put("first", first).put("last", last).put("email", email).put("birth", birth).put("acct", has(acct) ? acct : null)));
    } else out.add(CriteriaSpec.skip(5));

    // 6: same as 5 (multiple rows => choose most recent)
    if (has(first) && has(last) && has(email) && has(birth)) {
      String s = "SELECT d.* FROM `info` AS d WHERE d.TS_CUST_FIRST_NM = $first AND d.TS_CUST_LAST_NM = $last AND d.TS_CUST_EMAIL_ADDR_TXT = $email AND d.TS_CUST_BIRTH_DT = $birth AND " + acctMismatch +
              orderRecent + "LIMIT 50";
      out.add(new CriteriaSpec(6, s, JsonObject.create().put("first", first).put("last", last).put("email", email).put("birth", birth).put("acct", has(acct) ? acct : null)));
    } else out.add(CriteriaSpec.skip(6));

    // 7: add phone; single record
    if (has(first) && has(last) && has(email) && has(birth) && has(phone)) {
      String s = "SELECT d.* FROM `info` AS d WHERE d.TS_CUST_FIRST_NM = $first AND d.TS_CUST_LAST_NM = $last AND d.TS_CUST_EMAIL_ADDR_TXT = $email AND d.TS_CUST_BIRTH_DT = $birth AND d.TS_CUST_PHONE_NBR = $phone AND " + acctMismatch +
              orderRecent + "LIMIT 50";
      out.add(new CriteriaSpec(7, s, JsonObject.create().put("first", first).put("last", last).put("email", email).put("birth", birth).put("phone", phone).put("acct", has(acct) ? acct : null)));
    } else out.add(CriteriaSpec.skip(7));

    // 8: same as 7; multiple -> most recent
    if (has(first) && has(last) && has(email) && has(birth) && has(phone)) {
      String s = "SELECT d.* FROM `info` AS d WHERE d.TS_CUST_FIRST_NM = $first AND d.TS_CUST_LAST_NM = $last AND d.TS_CUST_EMAIL_ADDR_TXT = $email AND d.TS_CUST_BIRTH_DT = $birth AND d.TS_CUST_PHONE_NBR = $phone AND " + acctMismatch +
              orderRecent + "LIMIT 50";
      out.add(new CriteriaSpec(8, s, JsonObject.create().put("first", first).put("last", last).put("email", email).put("birth", birth).put("phone", phone).put("acct", has(acct) ? acct : null)));
    } else out.add(CriteriaSpec.skip(8));

    // 9: address + phone + name + email + birth; single record with 9-char prefix matches (street1, city, postal)
    if (has(first) && has(last) && has(email) && has(birth) && has(phone) && has(s1) && has(city) && has(postal)) {
      String s = "SELECT d.* FROM `info` AS d WHERE d.TS_CUST_FIRST_NM = $first AND d.TS_CUST_LAST_NM = $last AND d.TS_CUST_EMAIL_ADDR_TXT = $email AND d.TS_CUST_BIRTH_DT = $birth AND d.TS_CUST_PHONE_NBR = $phone AND " + acctMismatch + " " +
              "AND " + String.format(prefixEq, "TS_CUST_STREET_LINE_1_TXT", "s1", "TS_CUST_STREET_LINE_1_TXT", "s1", "s1", "TS_CUST_STREET_LINE_1_TXT") + " " +
              "AND " + String.format(prefixEq, "TS_CUST_CITY_NM", "city", "TS_CUST_CITY_NM", "city", "city", "TS_CUST_CITY_NM") + " " +
              "AND " + String.format(prefixEq, "TS_CUST_POSTAL_CD", "postal", "TS_CUST_POSTAL_CD", "postal", "postal", "TS_CUST_POSTAL_CD") + " " +
              orderRecent + "LIMIT 50";
      out.add(new CriteriaSpec(9, s, JsonObject.create().put("first", first).put("last", last).put("email", email).put("birth", birth).put("phone", phone).put("acct", has(acct) ? acct : null).put("s1", s1).put("city", city).put("postal", postal)));
    } else out.add(CriteriaSpec.skip(9));

    // 10: same as 9; multiple -> most recent
    if (has(first) && has(last) && has(email) && has(birth) && has(phone) && has(s1) && has(city) && has(postal)) {
      String s = "SELECT d.* FROM `info` AS d WHERE d.TS_CUST_FIRST_NM = $first AND d.TS_CUST_LAST_NM = $last AND d.TS_CUST_EMAIL_ADDR_TXT = $email AND d.TS_CUST_BIRTH_DT = $birth AND d.TS_CUST_PHONE_NBR = $phone AND " + acctMismatch + " " +
              "AND " + String.format(prefixEq, "TS_CUST_STREET_LINE_1_TXT", "s1", "TS_CUST_STREET_LINE_1_TXT", "s1", "s1", "TS_CUST_STREET_LINE_1_TXT") + " " +
              "AND " + String.format(prefixEq, "TS_CUST_CITY_NM", "city", "TS_CUST_CITY_NM", "city", "city", "TS_CUST_CITY_NM") + " " +
              "AND " + String.format(prefixEq, "TS_CUST_POSTAL_CD", "postal", "TS_CUST_POSTAL_CD", "postal", "postal", "TS_CUST_POSTAL_CD") + " " +
              orderRecent + "LIMIT 50";
      out.add(new CriteriaSpec(10, s, JsonObject.create().put("first", first).put("last", last).put("email", email).put("birth", birth).put("phone", phone).put("acct", has(acct) ? acct : null).put("s1", s1).put("city", city).put("postal", postal)));
    } else out.add(CriteriaSpec.skip(10));

    return out;
  }

  private CriteriaResult execute(CriteriaSpec spec) {
    long q0 = System.nanoTime();
    if (spec.skip) {
      long ms = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - q0);
      return new CriteriaResult(spec.criteria, 0, ms, "skipped", List.of());
    }
    try {
      QueryOptions opts = QueryOptions.queryOptions()
              .parameters(spec.params)
              .adhoc(false)
              .readonly(true)
              .timeout(Duration.ofMillis(120));
      QueryResult qr = scope.query(spec.statement, opts);
      List<JsonObject> docs = qr.rowsAsObject();
      long ms = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - q0);
      return new CriteriaResult(spec.criteria, docs.size(), ms, null, docs);
    } catch (Exception e) {
      long ms = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - q0);
      return new CriteriaResult(spec.criteria, 0, ms, e.getClass().getSimpleName() + ": " + e.getMessage(), List.of());
    }
  }

  private static Map<String, Object> mapOf(Object... kv) {
    Map<String, Object> m = new LinkedHashMap<>();
    for (int i = 0; i < kv.length; i += 2) m.put(kv[i].toString(), kv[i + 1]);
    return m;
  }

  // --------- Small helpers / data holders ---------
  private static class CriteriaSpec {
    final int criteria;
    final String statement;
    final JsonObject params;
    final boolean skip;
    CriteriaSpec(int c, String s, JsonObject p) { this.criteria = c; this.statement = s; this.params = p; this.skip = false; }
    static CriteriaSpec skip(int c) { return new CriteriaSpec(c, "", JsonObject.create(), true); }
    private CriteriaSpec(int c, String s, JsonObject p, boolean skip) { this.criteria = c; this.statement = s; this.params = p; this.skip = skip; }
  }

  private static class CriteriaResult {
    final int criteria;
    final int rows;
    final long tookMs;
    final String error;
    final List<JsonObject> docs;
    CriteriaResult(int c, int rows, long ms, String err, List<JsonObject> docs) {
      this.criteria = c; this.rows = rows; this.tookMs = ms; this.error = err; this.docs = docs;
    }
  }

  private static class CriteriaDecision {
    final Integer criteria;
    final JsonObject document;
    CriteriaDecision(Integer c, JsonObject d) { this.criteria = c; this.document = d; }
  }
}
