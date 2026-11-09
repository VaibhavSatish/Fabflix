# CS-122b-project1-team-null

**Project 3 Demo: [https://youtu.be/uZQshzPCEb8](https://youtu.be/uZQshzPCEb8)**

### Files containing Prepared Statements
- `AddStarServlet.java`
- `EmployeeLoginServlet.java`
- `LoginServlet.java`
- `MetadataServlet.java`
- `MoviesServlet.java`
- `OrderServlet.java`
- `SingleMovieServlet.java`
- `SingleStarServlet.java`

### Optimization
For parsing, we design multithreaded / parallel parser where 3 threads work on their own designated files.
Additionally, another optimization that we made is batch insertion to the database. Finally, we created a full table index to speed up querying
and reach the target goal of under 300ms. If we made done this naively, the parsing time would have taken 10 minutes which is now reduced to `6477ms`.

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