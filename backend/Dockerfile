# Builds every service. The target decides which one: docker build --target core .
FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /src
COPY .mvn .mvn
COPY mvnw pom.xml ./
COPY common common
COPY core-client core-client
COPY testing testing
COPY core core
COPY ingestion ingestion
COPY notification notification
COPY assistant assistant
COPY gateway gateway
# The cache keeps downloads between builds
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -q -DskipTests package
# Unpacked, libraries and our own code become separate layers. After a change, only the
# small one is new
RUN for service in core ingestion notification assistant gateway; do \
	java -Djarmode=tools -jar $service/target/$service.jar extract --layers --launcher --destination /out/$service; \
	done

FROM eclipse-temurin:21-jre-alpine AS runtime
WORKDIR /app
RUN adduser -D -u 10001 app
USER app
# Small heaps for a small computer. The ttl: ask for the address of another service again
# after 5 seconds, because it changes when that service is replaced. Java's default is 30
ENV JAVA_TOOL_OPTIONS="-Dsun.net.inetaddr.ttl=5 -Xmx160m -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Xss512k"
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]

FROM runtime AS core
COPY --from=build /out/core/dependencies/ /out/core/spring-boot-loader/ /out/core/snapshot-dependencies/ /out/core/application/ ./

FROM runtime AS ingestion
COPY --from=build /out/ingestion/dependencies/ /out/ingestion/spring-boot-loader/ /out/ingestion/snapshot-dependencies/ /out/ingestion/application/ ./

FROM runtime AS notification
COPY --from=build /out/notification/dependencies/ /out/notification/spring-boot-loader/ /out/notification/snapshot-dependencies/ /out/notification/application/ ./

FROM runtime AS assistant
COPY --from=build /out/assistant/dependencies/ /out/assistant/spring-boot-loader/ /out/assistant/snapshot-dependencies/ /out/assistant/application/ ./

FROM runtime AS gateway
COPY --from=build /out/gateway/dependencies/ /out/gateway/spring-boot-loader/ /out/gateway/snapshot-dependencies/ /out/gateway/application/ ./

