FROM eclipse-temurin:21-jre-alpine AS runtime

RUN addgroup -S aquasense && adduser -S aquasense -G aquasense

WORKDIR /app

COPY target/aquasense-backend-*.jar app.jar
RUN chown -R aquasense:aquasense /app

USER aquasense

EXPOSE 8080

ENV SPRING_PROFILES_ACTIVE=prod,oidc

ENTRYPOINT ["java", "-jar", "/app/app.jar"]