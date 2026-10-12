# CS-122b-project1-team-null

## Project 1 Submission
**Project Demo Video URL:** https://youtu.be/ehlkr7cwRNY

Contributions:

Anish Venkatesalu worked on the movies page, and home page.

Vaibhav Satish worked on the single movie and star page.


### Deployment 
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