FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY . .
ENV MAVEN_OPTS="-Xmx512m"
RUN chmod +x mvnw && ./mvnw -B -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /src/target/clearbay-0.0.1-SNAPSHOT.jar app.jar
ENV SPRING_PROFILES_ACTIVE=demo
ENV JAVA_OPTS="-Xms128m -Xmx384m"
EXPOSE 8080
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/app.jar"]
