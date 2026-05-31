FROM eclipse-temurin:25-jre
WORKDIR /app
COPY target/*-exec.jar /app/app.jar
EXPOSE 8081
ENTRYPOINT ["java","-jar","/app/app.jar"]
