#!/usr/bin/env bash



set -eo pipefail

mvn clean install
mvn clean package
cp target/cs122b-project1.war "${TOMCAT_HOME}"/webapps

