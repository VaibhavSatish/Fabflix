# CS-122b-project1-team-null

#### Project 2 Demo: https://www.youtube.com/watch?v=JY4v6qvTMcM&feature=youtu.be 

### Deployment 
> Before you get started: Add `FABFLIX_DB_USER` and `FABFLIX_DB_PASSWORD` to Tomcat's Environment Variables

To do this make sure your tomcat `catalina.properties` has the following lines to allow env passing:
```conf
org.apache.tomcat.util.digester.PROPERTY_SOURCE=org.apache.tomcat.util.digester.EnvironmentPropertySource
```

> Note: To run `deploy.sh` you must be in the `cs122b-project1-null/` directory

To setup your shell to run deploy.sh on Mac or Linux, add the following to your `~/.zshrc` or `~/.bashrc`:

```bash
# Maven
export MAVEN_HOME="/Applications/IntelliJ IDEA.app/Contents/plugins/maven-plugin/lib/maven3"
export PATH="$MAVEN_HOME/bin:$PATH"

# Tomcat
export TOMCAT_HOME="/opt/homebrew/opt/tomcat/libexec"
```

Additionally, if you are using homebrew, you will need to give write privilege to the `webapps/` directory.

```bash
sudo chown -R $(whoami) /opt/homebrew/opt/tomcat/libexec/webapps   
```
