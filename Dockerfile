FROM gradle:jdk17 AS build
WORKDIR /build-app
COPY . .
RUN chmod -R 777 ./
RUN ./gradlew :jar

FROM eclipse-temurin:17-jdk-focal
ARG SECRET_KEY
ARG DB_HOST
ARG DB_PORT
ARG DB_USER
ARG DB_PASSWORD

ENV SH_SECRET_KEY=${SECRET_KEY}
ENV SH_DATABASE_HOST=${DB_HOST}
ENV SH_DATABASE_PORT=${DB_PORT}
ENV SH_DATABASE_USER=${DB_USER}
ENV SH_DATABASE_PASSWORD=${DB_PASSWORD}

WORKDIR /app
EXPOSE 46730
COPY --from=build "/build-app/build/libs/SecretHitlerRelay-1.0.jar" .
CMD ["java", "-jar", "SecretHitlerRelay-1.0.jar"]