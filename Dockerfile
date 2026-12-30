FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN apk upgrade --no-cache && mkdir images && chown 10001 images
COPY target/phase3/ECommerce-0.0.1-SNAPSHOT.jar shop.jar
USER 10001
ENTRYPOINT ["java","-jar","shop.jar"]
