FROM maven:3.9.11-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
COPY src src
RUN mvn -B -ntp verify

FROM eclipse-temurin:17-jre
RUN apt-get update && apt-get install -y --no-install-recommends fontconfig fonts-dejavu-core && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY --from=build /app/target/yomgaq.jar /app/yomgaq.jar
COPY config /app/config
VOLUME ["/app/data", "/app/reports"]
EXPOSE 8787
ENTRYPOINT ["java", "-Xmx6g", "-jar", "/app/yomgaq.jar"]
CMD ["run", "--bind", "0.0.0.0", "--out", "reports/kazan"]
