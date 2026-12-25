FROM eclipse-temurin:17-jdk-jammy AS build

WORKDIR /workspace

RUN apt-get update \
	&& apt-get install -y --no-install-recommends ca-certificates curl \
	&& rm -rf /var/lib/apt/lists/*

COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN chmod +x mvnw

COPY src src
RUN ./mvnw -B -DskipTests package

FROM eclipse-temurin:17-jre-jammy

WORKDIR /app

ENV PORT=10000
ENV SPRING_PROFILES_ACTIVE=render

RUN groupadd --system --gid 10001 rentx \
	&& useradd --system --uid 10001 --gid rentx --home-dir /app --shell /usr/sbin/nologin rentx

COPY --from=build --chown=rentx:rentx /workspace/target/rentx-0.0.1-SNAPSHOT.jar /app/app.jar

USER rentx

EXPOSE 10000

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
