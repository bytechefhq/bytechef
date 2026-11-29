#!/bin/sh

JAVA_BASE_OPTS="-Dfile.encoding=UTF-8 -Duser.timezone=GMT \
  -Djava.io.tmpdir=/opt/bytechef/server/tmp \
  -Dloader.path=/opt/bytechef/external_jars \
  --enable-native-access=ALL-UNNAMED"

JAVA_SERVER_OPTS="-Dserver.tomcat.basedir=/opt/bytechef/server \
  -Dserver.tomcat.accesslog.directory=/opt/bytechef/server/logs"

available_cpus() {
  cpus=$(nproc 2>/dev/null || echo 1)
  quota=""
  period=""

  if [ -r /sys/fs/cgroup/cpu.max ]; then
    read -r quota period < /sys/fs/cgroup/cpu.max
  elif [ -r /sys/fs/cgroup/cpu/cpu.cfs_quota_us ] && [ -r /sys/fs/cgroup/cpu/cpu.cfs_period_us ]; then
    quota=$(cat /sys/fs/cgroup/cpu/cpu.cfs_quota_us)
    period=$(cat /sys/fs/cgroup/cpu/cpu.cfs_period_us)
  fi

  case "$quota" in
    ''|max|-1)
    ;;
    *)
      quota_cpus=$(( (quota + period - 1) / period ))

      if [ "$quota_cpus" -lt "$cpus" ]; then
        cpus=$quota_cpus
      fi
    ;;
  esac

  echo "$cpus"
}

if [ -z "${SPRING_THREADS_VIRTUAL_ENABLED:-}" ]; then
  AVAILABLE_CPUS=$(available_cpus)

  if [ "$AVAILABLE_CPUS" -le 2 ]; then
    echo "Disabling virtual threads on a host with ${AVAILABLE_CPUS} CPU(s). Set SPRING_THREADS_VIRTUAL_ENABLED=true to enable them."

    SPRING_THREADS_VIRTUAL_ENABLED=false

    export SPRING_THREADS_VIRTUAL_ENABLED
  fi
fi

SPRING_PROFILES="${SPRING_PROFILES_ACTIVE:-}"

case "${BYTECHEF_DATABASE:-}" in
  h2|H2)
    case ",${SPRING_PROFILES}," in
      *,h2,*)
      ;;
      *)
        if [ -n "$SPRING_PROFILES" ]; then
          SPRING_PROFILES="${SPRING_PROFILES},h2"
        else
          SPRING_PROFILES="prod,h2"
        fi
      ;;
    esac

    SPRING_PROFILES_ACTIVE="$SPRING_PROFILES"

    export SPRING_PROFILES_ACTIVE
  ;;
esac

case "$1" in
  liquibase)
    shift

    if [ -n "$SPRING_PROFILES" ]; then
      LIQUIBASE_PROFILES="liquibase,${SPRING_PROFILES}"
    else
      LIQUIBASE_PROFILES="liquibase"
    fi

    echo "Running Liquibase database migration..."

    exec java \
      $JAVA_BASE_OPTS \
      -jar server/server-app.jar \
      --spring.profiles.active="${LIQUIBASE_PROFILES}"
  ;;
  *)
    exec java \
      $JAVA_BASE_OPTS \
      $JAVA_SERVER_OPTS \
      -jar server/server-app.jar
  ;;
esac
