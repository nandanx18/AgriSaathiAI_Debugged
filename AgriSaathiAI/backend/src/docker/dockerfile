FROM eclipse-temurin:21-jdk-alpine
WORKDIR /app
COPY . .
RUN mkdir -p out && javac -d out $(find src -name '*.java')
CMD ["java", "-cp", "out", "AgriSaathiServer"]