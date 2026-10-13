ARG JAVA_BASE_IMAGE=amazoncorretto:25-alpine-jdk
FROM ${JAVA_BASE_IMAGE} AS build
ADD . /home/app/niem-api
COPY ./build/libs/api-2.0.jar /home/app/niem-api/target/niem-api-2.0.jar
RUN mkdir -p /opt/niem-api/db-backups
ENTRYPOINT ["java","-jar","/home/app/niem-api/target/niem-api-2.0.jar"]
# Allow branch-specific deployment environments to override the health endpoint
ENV HEALTHCHECK_URL=http://localhost:8080/v2/actuator/health
# Use the Actuator response to determine whether the container is ready
HEALTHCHECK --interval=10s --timeout=5s --start-period=30s --retries=12 CMD ["/bin/sh", "-c", "wget -q -O - \"$HEALTHCHECK_URL\" > /dev/null || exit 1"]
