# docker/dockerfile:1
FROM ghcr.io/graalvm/jdk-community:25i2-25.0.4 AS bytechef-runtime-job-extract

WORKDIR /extract

COPY build/libs/runtime-job-app.jar runtime-job-app.jar

RUN java -Djarmode=tools -jar runtime-job-app.jar extract --destination runtime-job --application-filename runtime-job-app.jar

FROM ghcr.io/graalvm/jdk-community:25i2-25.0.4 AS bytechef-runtime-job-base

ARG ARG_APPLICATION_HOME=/opt/bytechef

RUN mkdir ${ARG_APPLICATION_HOME}
RUN mkdir ${ARG_APPLICATION_HOME}/runtime-job
RUN mkdir ${ARG_APPLICATION_HOME}/runtime-job/tmp
RUN mkdir ${ARG_APPLICATION_HOME}/runtime-job/logs

WORKDIR /opt/bytechef

COPY --from=bytechef-runtime-job-extract /extract/runtime-job/lib runtime-job/lib
COPY --from=bytechef-runtime-job-extract /extract/runtime-job/runtime-job-app.jar runtime-job/runtime-job-app.jar

ENTRYPOINT [ \
    "java", \
    "-Dfile.encoding=UTF-8", \
    "-Duser.timezone=GMT", \
    "-Djava.io.tmpdir=/opt/bytechef/runtime-job/tmp", \
    "-jar", \
    "runtime-job/runtime-job-app.jar" \
]

FROM bytechef-runtime-job-base AS bytechef-runtime-job
