package com.example.criteria.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public class CriteriaRequest {
  @JsonProperty("TS_CUST_ACCT_ID")
  private String TS_CUST_ACCT_ID;

  @JsonProperty("TS_CUST_FIRST_NM")
  private String TS_CUST_FIRST_NM;

  @JsonProperty("TS_CUST_LAST_NM")
  private String TS_CUST_LAST_NM;

  @JsonProperty("TS_CUST_BIRTH_DT")
  private String TS_CUST_BIRTH_DT;

  @JsonProperty("TS_CUST_STREET_LINE_1_TXT")
  private String TS_CUST_STREET_LINE_1_TXT;

  @JsonProperty("TS_CUST_STREET_LINE_2_TXT")
  private String TS_CUST_STREET_LINE_2_TXT;

  @JsonProperty("TS_CUST_CITY_NM")
  private String TS_CUST_CITY_NM;

  @JsonProperty("TS_CUST_POSTAL_CD")
  private String TS_CUST_POSTAL_CD;

  @JsonProperty("TS_CUST_PHONE_NBR")
  private String TS_CUST_PHONE_NBR;

  @JsonProperty("TS_CUST_EMAIL_ADDR_TXT")
  private String TS_CUST_EMAIL_ADDR_TXT;

  public String getTS_CUST_ACCT_ID() { return TS_CUST_ACCT_ID; }
  public void setTS_CUST_ACCT_ID(String v) { this.TS_CUST_ACCT_ID = v; }

  public String getTS_CUST_FIRST_NM() { return TS_CUST_FIRST_NM; }
  public void setTS_CUST_FIRST_NM(String v) { this.TS_CUST_FIRST_NM = v; }

  public String getTS_CUST_LAST_NM() { return TS_CUST_LAST_NM; }
  public void setTS_CUST_LAST_NM(String v) { this.TS_CUST_LAST_NM = v; }

  public String getTS_CUST_BIRTH_DT() { return TS_CUST_BIRTH_DT; }
  public void setTS_CUST_BIRTH_DT(String v) { this.TS_CUST_BIRTH_DT = v; }

  public String getTS_CUST_STREET_LINE_1_TXT() { return TS_CUST_STREET_LINE_1_TXT; }
  public void setTS_CUST_STREET_LINE_1_TXT(String v) { this.TS_CUST_STREET_LINE_1_TXT = v; }

  public String getTS_CUST_STREET_LINE_2_TXT() { return TS_CUST_STREET_LINE_2_TXT; }
  public void setTS_CUST_STREET_LINE_2_TXT(String v) { this.TS_CUST_STREET_LINE_2_TXT = v; }

  public String getTS_CUST_CITY_NM() { return TS_CUST_CITY_NM; }
  public void setTS_CUST_CITY_NM(String v) { this.TS_CUST_CITY_NM = v; }

  public String getTS_CUST_POSTAL_CD() { return TS_CUST_POSTAL_CD; }
  public void setTS_CUST_POSTAL_CD(String v) { this.TS_CUST_POSTAL_CD = v; }

  public String getTS_CUST_PHONE_NBR() { return TS_CUST_PHONE_NBR; }
  public void setTS_CUST_PHONE_NBR(String v) { this.TS_CUST_PHONE_NBR = v; }

  public String getTS_CUST_EMAIL_ADDR_TXT() { return TS_CUST_EMAIL_ADDR_TXT; }
  public void setTS_CUST_EMAIL_ADDR_TXT(String v) { this.TS_CUST_EMAIL_ADDR_TXT = v; }
}
