# Couchbase Criteria Parallel (Java 21)

Runs 10 distinct search criteria in parallel and returns the first satisfied criteria + matching document where required.

## Endpoints
- `POST /demo/seed?count=10000` — Generate demo docs with a single N1QL `INSERT..SELECT`
- `GET  /demo/seed/query?count=10000` — Return that N1QL string
- `POST /demo/run-criteria` — Run criteria 1..10 concurrently; choose winner

## Build & Run
```bash
mvn spring-boot:run
```

Configure Couchbase in `src/main/resources/application.yml` (bucket `CITI`, scope `cde`, collection `info`).

## Example call
```bash
curl -s -X POST "http://localhost:8080/demo/run-criteria"   -H "Content-Type: application/json"   -d '{
    "TS_CUST_ACCT_ID":"ACC0000001",
    "TS_CUST_FIRST_NM":"JANE",
    "TS_CUST_LAST_NM":"DOE",
    "TS_CUST_BIRTH_DT":"1980-01-01",
    "TS_CUST_EMAIL_ADDR_TXT":"demo@example.com",
    "TS_CUST_PHONE_NBR":"555-000-0000",
    "TS_CUST_STREET_LINE_1_TXT":"123 MAIN ST",
    "TS_CUST_STREET_LINE_2_TXT":"APT 1",
    "TS_CUST_CITY_NM":"CITY",
    "TS_CUST_POSTAL_CD":"12345"
  }' | jq
```

## Indexes
```sql
CREATE INDEX idx_c1 ON `CITI`.`cde`.`info`
(TS_CUST_FIRST_NM, TS_CUST_LAST_NM, TS_CUST_ACCT_ID, TS_CUST_BIRTH_DT, TS_CUST_ATTR35_DT);

CREATE INDEX idx_c2 ON `CITI`.`cde`.`info`
(TS_CUST_FIRST_NM, TS_CUST_ACCT_ID, TS_CUST_EMAIL_ADDR_TXT, TS_CUST_BIRTH_DT, TS_CUST_LAST_NM, TS_CUST_ATTR35_DT);

CREATE INDEX idx_c3 ON `CITI`.`cde`.`info`
(TS_CUST_FIRST_NM, TS_CUST_ACCT_ID, TS_CUST_PHONE_NBR, TS_CUST_BIRTH_DT, TS_CUST_LAST_NM, TS_CUST_ATTR35_DT);

CREATE INDEX idx_c4 ON `CITI`.`cde`.`info`
(TS_CUST_FIRST_NM, TS_CUST_ACCT_ID, TS_CUST_CITY_NM, TS_CUST_BIRTH_DT, TS_CUST_STREET_LINE_1_TXT, TS_CUST_STREET_LINE_2_TXT, TS_CUST_LAST_NM, TS_CUST_ATTR35_DT);

CREATE INDEX idx_c5 ON `CITI`.`cde`.`info`
(TS_CUST_FIRST_NM, TS_CUST_LAST_NM, TS_CUST_EMAIL_ADDR_TXT, TS_CUST_BIRTH_DT, TS_CUST_ACCT_ID, TS_CUST_ATTR35_DT);

CREATE INDEX idx_c7 ON `CITI`.`cde`.`info`
(TS_CUST_FIRST_NM, TS_CUST_LAST_NM, TS_CUST_EMAIL_ADDR_TXT, TS_CUST_BIRTH_DT, TS_CUST_PHONE_NBR, TS_CUST_ACCT_ID, TS_CUST_ATTR35_DT);

CREATE INDEX idx_c9 ON `CITI`.`cde`.`info`
(TS_CUST_FIRST_NM, TS_CUST_LAST_NM, TS_CUST_EMAIL_ADDR_TXT, TS_CUST_BIRTH_DT, TS_CUST_PHONE_NBR,
 TS_CUST_STREET_LINE_1_TXT, TS_CUST_CITY_NM, TS_CUST_POSTAL_CD, TS_CUST_ACCT_ID, TS_CUST_ATTR35_DT);
```

## Requests
```bash
curl -s -X POST "http://localhost:8080/demo/run-criteria" \
  -H "Content-Type: application/json" \
  -d '{"TS_CUST_ACCT_ID":"ACC0000000","TS_CUST_FIRST_NM":"JANE","TS_CUST_LAST_NM":"DOE","TS_CUST_BIRTH_DT":"1980-01-01"}' | jq


curl -s -X POST "http://localhost:8080/demo/run-criteria" \
  -H "Content-Type: application/json" \
  -d '{"TS_CUST_ACCT_ID":"ACC0000000","TS_CUST_FIRST_NM":"JANE","TS_CUST_LAST_NM":"SMITH","TS_CUST_EMAIL_ADDR_TXT":"demo@example.com","TS_CUST_BIRTH_DT":"1980-01-01"}' | jq

curl -s -X POST "http://localhost:8080/demo/run-criteria" \
  -H "Content-Type: application/json" \
  -d '{"TS_CUST_ACCT_ID":"ACC0000000","TS_CUST_FIRST_NM":"JANE","TS_CUST_LAST_NM":"SMITH","TS_CUST_PHONE_NBR":"555-000-0000","TS_CUST_BIRTH_DT":"1980-01-01"}' | jq

curl -s -X POST "http://localhost:8080/demo/run-criteria" \
  -H "Content-Type: application/json" \
  -d '{"TS_CUST_ACCT_ID":"ACC0000000","TS_CUST_FIRST_NM":"JANE","TS_CUST_LAST_NM":"SMITH","TS_CUST_BIRTH_DT":"1980-01-01","TS_CUST_CITY_NM":"CITY","TS_CUST_STREET_LINE_1_TXT":"123 MAIN ST","TS_CUST_STREET_LINE_2_TXT":"APT 1"}' | jq

# omit acct or pass an invalid one like BAD9999999
curl -s -X POST "http://localhost:8080/demo/run-criteria" \
  -H "Content-Type: application/json" \
  -d '{"TS_CUST_FIRST_NM":"JANE","TS_CUST_LAST_NM":"DOE","TS_CUST_EMAIL_ADDR_TXT":"demo@example.com","TS_CUST_BIRTH_DT":"1980-01-01"}' | jq
```