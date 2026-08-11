# Third-Party Licenses

This document records the direct dependencies declared by `pom.xml`. Versions
were resolved from the Maven dependency tree on August 11, 2026. Each
dependency remains subject to its own license; nothing in the project's AGPLv3
license replaces or limits those terms.

This list is intended for source-repository attribution. A distributor that
publishes a JAR, container image, installer, or other binary must also preserve
the license and NOTICE files embedded in all direct and transitive dependency
artifacts and must repeat the audit after changing dependency versions.

## Direct runtime and compile dependencies

| Component | Resolved version | License |
| --- | ---: | --- |
| Google Cloud Vertex AI | 1.45.0 | Apache License 2.0 |
| Spring Boot starters and Spring Framework | 3.5.12 / 6.2.17 | Apache License 2.0 |
| Apache HttpClient 5 | 5.5.2 | Apache License 2.0 |
| Brotli Java decoder | 0.1.2 | MIT License |
| jaudiotagger | 3.0.1 | GNU Lesser General Public License (LGPL) |
| Google Cloud Speech v2 protobuf | 4.80.0 | Apache License 2.0 |
| Google Cloud Text-to-Speech v1 protobuf | 2.95.0 | Apache License 2.0 |
| gRPC Java | 1.76.2 | Apache License 2.0 |
| Spring Security Crypto | 6.5.9 | Apache License 2.0 |
| WebAuthn4J Core | 0.30.0.RELEASE | Apache License 2.0 |
| MyBatis-Plus | 3.5.9 | Apache License 2.0 |
| Flyway Community | 11.7.2 | Apache License 2.0 |
| Caffeine | 3.2.3 | Apache License 2.0 |
| MySQL Connector/J | 9.6.0 | GPLv2 with Universal FOSS Exception 1.0 |
| ClickHouse JDBC | 0.9.2 | Apache License 2.0 |
| Lombok | 1.18.44 | MIT License |

The Spring Boot configuration processor is licensed under Apache License 2.0.
Test dependencies, including Spring Boot Test and gRPC InProcess, are not part
of the runtime artifact and retain the licenses published with their Maven
artifacts.

## License references

- Apache License 2.0: https://www.apache.org/licenses/LICENSE-2.0
- MIT License: https://opensource.org/license/mit
- GNU LGPL: https://www.gnu.org/licenses/lgpl.html
- MySQL Connector/J license information:
  https://www.mysql.com/about/legal/licensing/foss-exception/
- Spring project licenses: https://spring.io/projects
- Google Cloud Java licenses: https://github.com/googleapis/google-cloud-java
- gRPC Java license: https://github.com/grpc/grpc-java
- WebAuthn4J license: https://github.com/webauthn4j/webauthn4j
- MyBatis-Plus license: https://github.com/baomidou/mybatis-plus
- Flyway license: https://github.com/flyway/flyway
- Caffeine license: https://github.com/ben-manes/caffeine
- ClickHouse Java client license: https://github.com/ClickHouse/clickhouse-java
- Lombok license: https://projectlombok.org/LICENSE

## Repository media

The files `assets/zh16.wav` and `assets/en16.wav` are project test fixtures.
Before publishing or redistributing them, the publisher must confirm that the
recordings contain no private voice data and that the project has permission
to distribute their audio content. This license review could not establish the
origin or redistribution terms of those recordings.
