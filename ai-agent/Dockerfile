FROM eclipse-temurin:25-jre
WORKDIR /app
COPY target/ai-agent-0.0.1.jar /app/app.jar
EXPOSE 8082
ENTRYPOINT ["java","-jar","/app/app.jar"]
