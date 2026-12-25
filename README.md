# search-api

Public API of search-engine (Spring Boot). Phase 0: health endpoint only.
Project docs and local Qdrant are in the sibling `infra` repo.

Needs JDK 21 (`JAVA_HOME` must point to it).

    ./mvnw test
    ./mvnw spring-boot:run   # http://localhost:8080/actuator/health
