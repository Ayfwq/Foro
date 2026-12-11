FROM maven:3.9.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY backend/ ./
ARG MAVEN_MIRROR_URL
RUN if [ -n "$MAVEN_MIRROR_URL" ]; then \
      mkdir -p /root/.m2; \
      printf '<settings><mirrors><mirror><id>foro-build-mirror</id><mirrorOf>central</mirrorOf><url>%s</url></mirror></mirrors></settings>\n' "$MAVEN_MIRROR_URL" > /root/.m2/settings.xml; \
    fi; \
    mvn -B -ntp -DskipTests package

FROM eclipse-temurin:17-jre-jammy
ARG MODULE
WORKDIR /app
COPY --from=build /build/${MODULE}/target/${MODULE}.jar /app/app.jar
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
