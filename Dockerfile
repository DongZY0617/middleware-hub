# syntax=docker/dockerfile:1

# ---------- build ----------
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY pom.xml ./
COPY src ./src
RUN mvn -B -ntp -DskipTests package

# ---------- runtime ----------
FROM eclipse-temurin:17-jre
LABEL org.opencontainers.image.title="Middleware Hub" \
      org.opencontainers.image.description="Descriptor-driven local middleware workbench" \
      org.opencontainers.image.licenses="MIT"

RUN useradd --create-home --uid 10001 mwhub
WORKDIR /app
COPY --from=build /src/target/middleware-hub-*.jar /app/middleware-hub.jar
COPY registry/middlewares.yaml /app/registry/middlewares.yaml

# Inside a container the loopback address is unreachable from the host,
# so the embedded server must listen on all interfaces. Publish with
#   docker run --rm -p 127.0.0.1:9080:9080 ...
# to keep the port host-local.
ENV SERVER_ADDRESS=0.0.0.0 \
    HOME=/home/mwhub \
    JAVA_OPTS=""

USER mwhub
EXPOSE 9080
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/middleware-hub.jar"]
