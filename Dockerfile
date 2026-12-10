# FundBridge on Render (or any Docker host).
# Render sets PORT; FundBridge then listens on 0.0.0.0:PORT. Set API_KEY as an environment
# variable in the Render dashboard (never in this file). API_URL and MODEL have ILMU defaults.
FROM eclipse-temurin:17-jdk
WORKDIR /app
COPY src ./src
COPY web ./web
COPY run.sh run.bat ./
RUN javac --release 17 -encoding UTF-8 -d out src/*.java
CMD ["java", "-cp", "out", "Main"]
