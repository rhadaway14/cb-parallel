package com.example.criteria;

import com.couchbase.client.java.*;
import com.couchbase.client.java.env.ClusterEnvironment;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
@EnableConfigurationProperties(App.CbProps.class)
public class App {
  public static void main(String[] args) { SpringApplication.run(App.class, args); }

  @Bean(destroyMethod = "shutdown")
  ClusterEnvironment env() {
    return ClusterEnvironment.builder().build();
  }

  @Bean(destroyMethod = "disconnect")
  Cluster cluster(ClusterEnvironment env, CbProps p) {
    Cluster cluster = Cluster.connect(p.connectionString,
        ClusterOptions.clusterOptions(p.username, p.password).environment(env));
    cluster.bucket(p.bucket).waitUntilReady(java.time.Duration.ofSeconds(10));
    return cluster;
  }

  @Bean Bucket bucket(Cluster cluster, CbProps p) { return cluster.bucket(p.bucket); }
  @Bean Scope scope(Bucket bucket, CbProps p) { return bucket.scope(p.scope); }
  @Bean com.couchbase.client.java.Collection collection(Scope scope, CbProps p) { return scope.collection(p.collection); }

  @ConfigurationProperties(prefix = "couchbase")
  public static class CbProps {
    public String connectionString, username, password, bucket, scope, collection;
    public String getConnectionString() { return connectionString; } public void setConnectionString(String s) { this.connectionString = s; }
    public String getUsername() { return username; } public void setUsername(String s) { this.username = s; }
    public String getPassword() { return password; } public void setPassword(String s) { this.password = s; }
    public String getBucket() { return bucket; } public void setBucket(String s) { this.bucket = s; }
    public String getScope() { return scope; } public void setScope(String s) { this.scope = s; }
    public String getCollection() { return collection; } public void setCollection(String s) { this.collection = s; }
  }
}
