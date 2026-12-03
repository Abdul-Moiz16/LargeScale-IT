# build the jar with the full JDK
FROM docker.io/library/eclipse-temurin:25-jdk AS build
WORKDIR /app
# build files first, so the dependency download is cached until pom.xml changes
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN ./mvnw -B dependency:go-offline
# then the code; tests are skipped here because the CI test stage runs them
COPY src src
RUN ./mvnw -B package -DskipTests

#  only the jar on a smaller Java runtime, no Maven, no source code
FROM docker.io/library/eclipse-temurin:25-jre
WORKDIR /app
# run as a normal user, not root
RUN useradd --system app
COPY --from=build /app/target/food-delivery-*.jar app.jar
USER app
EXPOSE 8080
# settings (GITLAB_*, S3_*) come from environment variables at run time, never from the image
ENTRYPOINT ["java", "-jar", "app.jar"]