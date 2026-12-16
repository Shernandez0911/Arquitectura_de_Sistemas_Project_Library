# Stage 1: build. The JDK compiles the code and Gradle makes the start script and the jars.
FROM eclipse-temurin:21-jdk-noble AS build
WORKDIR /workspace
# Copy only the Gradle files first. They change rarely, so the layers below stay in the cache.
COPY gradlew settings.gradle build.gradle ./
COPY gradle ./gradle
# The files can have Windows line endings (CRLF). Remove them, and make gradlew executable.
RUN sed -i 's/\r$//' gradlew && chmod +x gradlew
# Dependency layer. Method: build a stub source set with one Java class and one proto file.
# The build downloads Gradle, all runtime jars, and protoc. The dependencies task does not download protoc.
RUN mkdir -p src/main/java src/main/proto
RUN echo 'public class Stub {}' > src/main/java/Stub.java
RUN echo 'syntax = "proto3"; message Stub {}' > src/main/proto/stub.proto
RUN ./gradlew installDist -x test --no-daemon
# Remove the stub files and the stub build. The downloaded files stay in the Gradle cache.
RUN rm -rf src build .gradle
# Copy the real source last. A change in src does not download the dependencies again.
COPY src ./src
RUN ./gradlew installDist -x test --no-daemon

# Stage 2: runtime. The JRE runs the application. The image holds no JDK, no Gradle, and no source.
FROM eclipse-temurin:21-jre-noble AS runtime
# Create a system user. The application does not run as root.
RUN groupadd --system app
RUN useradd --system --gid app --home-dir /app --no-create-home --shell /usr/sbin/nologin app
WORKDIR /app
COPY --from=build --chown=app:app /workspace/build/install/library /app
# The data folder. The user app owns it, so SQLite can create the file there.
RUN mkdir /data
RUN chown app:app /data
ENV DB_PATH=/data/database.db
# The gRPC server must bind to all interfaces. A published port cannot reach 127.0.0.1.
ENV GRPC_BIND_HOST=0.0.0.0
USER app
EXPOSE 7070 50051
# Exec form: the Java process gets the stop signal, and the shutdown hooks of App run.
CMD ["/app/bin/library"]
