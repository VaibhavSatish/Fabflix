#!/usr/bin/env bash



set -eo pipefail

mvn clean package
cp target/fabflix.war "${TOMCAT_HOME}"/webapps

