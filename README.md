# Autotouch Java & Kotlin SDK

[![JitPack](https://jitpack.io/v/Autotouch-AI/autotouch-java.svg)](https://jitpack.io/#Autotouch-AI/autotouch-java)
[![CI](https://github.com/Autotouch-AI/autotouch-java/actions/workflows/ci.yml/badge.svg)](https://github.com/Autotouch-AI/autotouch-java/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

Official Java and Kotlin SDK for [Autotouch AI](https://www.autotouch.ai).

Autotouch is the outbound harness that puts account research, buying signals, verified emails and mobile numbers, multichannel sequences, a parallel dialer (up to 6 lines at once), and a unified inbox in one workspace—so both AI agents and reps work from the full context, whether you automate outreach or keep rep approval in the loop.

- **Zero external runtime dependencies** — built directly on Java 11's `java.net.http.HttpClient` with a built-in RFC 8259 JSON codec.
- **Java 11+ and Kotlin JVM compatible** — compiled with `--release 11` bytecode, immutable and thread-safe `AutotouchClient`.
- **Clear error handling** — non-2xx responses throw `AutotouchException` with HTTP status code, raw response body, parsed error message, and `X-Request-Id`.
- **Full Maven metadata** — includes `-sources.jar`, `-javadoc.jar`, and complete POM metadata ready for JitPack and Maven Central.

## Installation (JitPack)

### Maven

Add the JitPack repository to your `pom.xml`:

```xml
<repositories>
    <repository>
        <id>jitpack.io</id>
        <url>https://jitpack.io</url>
    </repository>
</repositories>
```

Add the dependency:

```xml
<dependency>
    <groupId>com.github.Autotouch-AI</groupId>
    <artifactId>autotouch-java</artifactId>
    <version>v0.1.0</version>
</dependency>
```

### Gradle (Groovy DSL)

Add JitPack to `settings.gradle` (or `build.gradle`):

```groovy
repositories {
    mavenCentral()
    maven { url 'https://jitpack.io' }
}
```

Add the dependency:

```groovy
dependencies {
    implementation 'com.github.Autotouch-AI:autotouch-java:v0.1.0'
}
```

### Gradle (Kotlin DSL)

Add JitPack to `settings.gradle.kts`:

```kotlin
repositories {
    mavenCentral()
    maven(url = "https://jitpack.io")
}
```

Add the dependency:

```kotlin
dependencies {
    implementation("com.github.Autotouch-AI:autotouch-java:v0.1.0")
}
```

## Authentication

Generate a scoped Developer API Key in [Autotouch](https://app.autotouch.ai) (**Settings -> Developer API Keys**). See the [REST API documentation](https://www.autotouch.ai/docs/api) and [Quickstart](https://www.autotouch.ai/docs/api/quickstart) for required scopes such as `leads:read`, `leads:write`, `companies:read`, and `companies:write`.

Set `AUTOTOUCH_API_KEY` in your environment and initialize the client with `AutotouchClient.fromEnv()`, or pass your key via the constructor or builder:

```bash
export AUTOTOUCH_API_KEY="your-api-key"
```

```java
import ai.autotouch.sdk.AutotouchClient;
import java.util.Map;

AutotouchClient client = AutotouchClient.fromEnv();
Map<String, Object> auth = client.checkAuth();
System.out.println("Authenticated as " + auth.get("email") + " (scopes: " + auth.get("granted_scopes") + ")");
```

You can also configure a custom base URL, timeout, or shared `java.net.http.HttpClient`:

```java
import ai.autotouch.sdk.AutotouchClient;
import java.net.http.HttpClient;
import java.time.Duration;

AutotouchClient client = AutotouchClient.builder()
        .apiKey("your-api-key")
        .baseUrl("https://app.autotouch.ai/api")
        .httpClient(HttpClient.newHttpClient())
        .timeout(Duration.ofSeconds(30))
        .build();
```

## Quickstart

### Java

```java
import ai.autotouch.sdk.AutotouchClient;
import ai.autotouch.sdk.AutotouchException;

import java.util.List;
import java.util.Map;

public class Example {
    public static void main(String[] args) {
        AutotouchClient client = AutotouchClient.fromEnv();

        // Create a lead
        Map<String, Object> lead = client.createLead(Map.of(
                "email", "alex@acme.com",
                "first_name", "Alex",
                "last_name", "Rivera",
                "title", "VP of Sales",
                "company_name", "Acme Corp",
                "company_domain", "acme.com",
                "lead_status", "qualified"
        ));
        String leadId = (String) lead.get("id");

        // Fetch a lead by ID
        Map<String, Object> fetched = client.getLead(leadId);

        // Update scalar profile fields (PUT /leads/{id})
        client.updateLead(leadId, Map.of("title", "SVP of Sales"));

        // Merge additional email or phone contact channels (POST /leads/{id}/contact-channels)
        client.addLeadContactChannel(
                leadId,
                List.of("alex.rivera@acme.com"),
                List.of("+14155550199")
        );

        // Query leads
        Map<String, Object> leadPage = client.queryLeads(Map.of(
                "search", "acme.com",
                "pagination", Map.of("limit", 25)
        ));

        // Delete leads using canonical selection payload
        client.deleteLeads(List.of(leadId));

        // Create a company (employee_count is serialized as a string)
        Map<String, Object> company = client.createCompany(Map.of(
                "name", "Acme Corp",
                "domain", "acme.com",
                "industry", "Software",
                "employee_count", "120",
                "city", "New York",
                "country", "United States"
        ));
        String companyId = (String) company.get("id");

        // Fetch and update mutable company fields (PATCH /companies/{id}; domain is omitted)
        client.getCompany(companyId);
        client.updateCompany(companyId, Map.of("industry", "B2B SaaS"));

        // Query and delete companies
        client.queryCompanies(Map.of(
                "search", "acme.com",
                "qualified_only", false,
                "limit", 25
        ));
        client.deleteCompanies(List.of(companyId));
    }
}
```

### Kotlin

```kotlin
import ai.autotouch.sdk.AutotouchClient

fun main() {
    val client = AutotouchClient.fromEnv()

    val auth = client.checkAuth()
    println("Authenticated as ${auth["email"]}")

    val lead = client.createLead(
        mapOf(
            "email" to "alex@acme.com",
            "first_name" to "Alex",
            "last_name" to "Rivera",
            "title" to "VP of Sales",
            "company_name" to "Acme Corp"
        )
    )
    println("Created lead: ${lead["id"]}")
}
```

### Error Handling

Non-2xx responses throw `AutotouchException`:

```java
try {
    client.checkAuth();
} catch (AutotouchException ex) {
    if (ex.isAuthError()) {
        System.err.println("Authentication failed (" + ex.getStatusCode() + "): " + ex.getMessage());
    } else if (ex.isNotFound()) {
        System.err.println("Resource not found: " + ex.getMessage());
    } else if (ex.isRateLimited()) {
        System.err.println("Rate limited: " + ex.getMessage());
    } else {
        System.err.println("API error (" + ex.getStatusCode() + "): " + ex.getMessage());
    }
}
```

## API Reference

| Method | HTTP Endpoint | Description |
| --- | --- | --- |
| `checkAuth()` | `GET /auth/check` | Verify credentials and inspect granted scopes |
| `createLead(lead)` | `POST /leads/` | Create a lead |
| `getLead(id)` | `GET /leads/{id}` | Retrieve a lead by ID |
| `updateLead(id, fields)` | `PUT /leads/{id}` | Update a lead's scalar profile fields |
| `addLeadContactChannel(id, channels)` | `POST /leads/{id}/contact-channels` | Merge email or phone contact channels onto a lead |
| `addLeadContactChannel(id, emails, phones)` | `POST /leads/{id}/contact-channels` | Convenience overload to merge email and phone lists |
| `queryLeads(query)` / `queryLeads()` | `POST /leads/query` | Search, filter, and paginate leads |
| `deleteLeads(ids)` | `POST /leads/delete` | Delete one or more leads (`{"selection":{"mode":"ids","ids":[...]}}`) |
| `createCompany(company)` | `POST /companies/` | Create a company (`employee_count` sent as string) |
| `getCompany(id)` | `GET /companies/{id}` | Retrieve a company by ID |
| `updateCompany(id, fields)` | `PATCH /companies/{id}` | Update mutable company fields (`domain` omitted) |
| `queryCompanies(query)` / `queryCompanies()` | `POST /companies/query` | Search, filter, and paginate companies |
| `deleteCompanies(ids)` | `POST /companies/delete` | Delete one or more companies (`{"selection":{"mode":"ids","ids":[...]}}`) |

## Building from Source

```bash
mvn -B test package javadoc:jar source:jar
```

The `pom.xml` includes full Maven Central Portal metadata (`name`, `description`, `url`, `licenses`, `developers`, `scm`), `-sources.jar` and `-javadoc.jar` packaging, and an opt-in `-Pmaven-central` profile for GPG signing and Sonatype Central Portal deployment.

## Related Resources

- [Autotouch AI](https://www.autotouch.ai)
- [REST API Documentation](https://www.autotouch.ai/docs/api)
- [REST API Quickstart](https://www.autotouch.ai/docs/api/quickstart)
- [Autotouch App](https://app.autotouch.ai)
- [JitPack Package](https://jitpack.io/#Autotouch-AI/autotouch-java)

## License

MIT — see [LICENSE](LICENSE).
