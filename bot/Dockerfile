FROM eclipse-temurin:25-jre
WORKDIR /app
COPY target/bot-0.0.1.jar /app/app.jar
EXPOSE 8080 8011
ENTRYPOINT ["java","-jar","/app/app.jar"]
