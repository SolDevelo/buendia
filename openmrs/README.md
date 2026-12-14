# Buendia server (OpenMRS module)

This repository contains the Buendia OpenMRS module.
On the `drc-pilot` branch it works with OpenMRS Platform 1.10.x;
on the `evolution` branch it works with OpenMRS Platform 2.8.x (see below).
See the [Buendia wiki](https://github.com/projectbuendia/buendia/wiki) for more details about the project and about the Buendia app that accesses the API provided by this module.

## On OpenMRS Platform 2.8 (`evolution` branch)

The module builds against core 2.8.9 with Java 1.8 bytecode and runs on Java 17 and MySQL 8, with the
module versions LIME EMR runs: REST 3.5.0, Reporting 2.1.0, legacyui 2.1.0, plus XForms 5.0.0.
The developer setup below describes the 1.10.x build.

- **Build and test:** from `openmrs/`, with JDK 8 and Maven 3.6.3 or later,
  `mvn clean install -pl api,omod -Dmaven.gitcommitid.skip=true`.
- **Required modules:** `webservices.rest`, `xforms` 5.0.0 and `legacyui`. The tablet's forms and the form
  save path (XSLT to HL7) go through XForms, as on 1.10; the admin pages, print pages and the admin link
  need legacyui.
- **Text the tablet posts is stored as typed.** legacyui's XSS filter (`org.openmrs.web.xss.XSSFilter`)
  HTML-encodes every non-GET request body on core 2.x. `PostedText` decodes the posted JSON once in
  `BaseResource.create` and `update`, only when that filter's wrapper is in the request chain.
- **Providers created through `POST /providers` get a person**, because core 2.x names a provider from its
  person; a blank name part is stored as `.`, as for patients. Each name part is limited to the `person_name`
  column (50 characters for given and family names; 1.10 stored the whole name in `provider.name`, 255).
  `full_name` joins the given, middle and family names, so providers created in LIME or O3 show their full
  name too.
- **The XForms XSLT is written at module start.** XForms reads it from `clob_datatype_storage` under
  `buendia_clob_xform_instance_xslt`; `XformXsltSeed` writes it from the module's `obs.xFormXslt` when the
  row is missing or holds other text, so an XSLT change ships with the omod.
- **Seed data a fresh 2.8 database needs** (the 1.10 seed database carries it): encounter types
  `ADULTINITIAL` and `ADULTRETURN`, Yes/No concepts 1065/1066 (by CIEL uuid), and the global properties
  `xforms.encounterDateIncludesTime=true` (without it the tablet's forms record the encounter date without
  its time) and `formentry.infopath_server_url`. The LIME "Ebola" site (SolDevelo/LIME-EMR `sites/ebola`)
  ships the encounter types and global properties as Initializer config.
- **Known differences from 1.10:**
  - Core 2.x stores dates and times without milliseconds.
  - An order whose stop time is exactly 00:00:00 (server time zone) is stored as 23:59:59 that day:
    core 2.x applies its end-of-day rule whatever the milliseconds, so the tablet's +1 ms guard no longer
    avoids it. The tablet's stop times are its own clock plus whole days, so this needs an order entered
    at exactly midnight.
  - The guest provider is named "Guest Provider" (given "Guest", family "Provider").

## Developer setup

Follow the instructions below to get your system set up to do Buendia server development.

You can also refer to the following notes on [setting up Buendia on a fresh Debian stretch install](README-debian.md).

### Prerequisites

##### JDK 7 (note OpenMRS does not work with JDK 8!)
  * If `java -version` does not report version 1.7.x, install JDK 7:
      * Debian Linux: `sudo apt-get install openjdk-7-jdk`
      * Mac OS: Download from [Oracle](https://www.oracle.com/technetwork/java/javase/downloads/java-archive-downloads-javase7-521261.html)
  * At this point, JDK 7 is almost certainly not the default on your system.
      * `export JAVA_HOME=$(/usr/libexec/java_home -v1.7)` works in bash to fix this -- then run `java -version` to confirm

##### Apache Maven

  * AMI Linux: `sudo wget http://repos.fedorapeople.org/repos/dchen/apache-maven/epel-apache-maven.repo -O /etc/yum.repos.d/epel-apache-maven.repo; sudo sed -i s/\$releasever/6/g /etc/yum.repos.d/epel-apache-maven.repo; sudo yum install -y apache-maven`
  * Debian Linux: `sudo apt-get install maven`
  * Mac OS: `brew install maven`
  * Mac OS (alternate):
      * Visit https://maven.apache.org/download.cgi and download the **Binary zip archive**.
      * Unzip the archive in your home directory.
      * Add the `bin` subdirectory of the unpacked archive (e.g. `$HOME/apache-maven-3.3.3/bin`) to your shell's `PATH`.
      * Confirm that the `mvn` command works by running `mvn -v`.

##### MySQL Server 5.6

**Note:** It's critical that MySQL 5.6 is installed, and not a newer version. The version of OpenMRS we're currently using hardcodes `storage_engine=InnoDB` into the connection parameters, and that parameter was [removed in 5.7.5](http://dev.mysql.com/doc/refman/5.7/en/server-system-variables.html#sysvar_storage_engine), so OpenMRS never connects to the database if a newer version is installed.

  * AMI Linux: `sudo yum install -y mysql56-server; sudo mysql_install_db; sudo chown -R mysql.mysql /var/lib/mysql; service mysqld start`
  * Debian Linux: `sudo apt-get install mysql-server`
  * Mac OS:
      * Go to http://dev.mysql.com/downloads/mysql/ and download the **DMG Archive** for your Mac OS version.
      * Open the downloaded file and then open the .pkg file within to install it.
      * Open System Preferences > MySQL and click **Start MySQL Server** to bring the server up.

##### Python 2.6 or 2.7 and the MySQLdb Python module

Most likely, you already have Python 2 installed with your operating system, so you only need to add the MySQLdb module.

  * AMI Linux: `sudo yum install -y mysql-devel python-devel MySQL-python gcc; sudo easy_install MySQL-python`
  * Debian Linux: `sudo apt-get install python python-mysqldb`
  * Mac OS: `sudo pip install mysqlclient`

##### IntelliJ IDEA
  * Download the Community Edition at https://www.jetbrains.com/idea/download/ and follow the [setup instructions](https://www.jetbrains.com/idea/help/basics-and-installation.html#d1847332e131).


### Building and running the server

1.  Get the Buendia server source code:

        git clone https://github.com/projectbuendia/buendia
        cd buendia

2.  Set up a OpenMRS server configured to use MySQL and initialize the MySQL database with the "dev" site configuration:

        tools/openmrs_setup dev

3.  Build the Buendia module and set up an OpenMRS server with the module installed:

        tools/openmrs_build

4.  Start the server:

        tools/openmrs_run

5.  When you see the line:

        [INFO] Starting ProtocolHandler ["http-bio-8080"]

    the server is ready, and you can log in at [[http://localhost:9000/openmrs/]] as "buendia" with password "buendia".

6.  Apply a buendia profile. See [Setting Up A Buendia Profile](https://github.com/projectbuendia/buendia/wiki/Setting-Up-a-Buendia-profile) for more information.

After `tools/openmrs_build` is done, your freshly built module will be an `.omod` file in `openmrs-project/server/openmrs/RELEASE/modules`.  If you need to install it into an OpenMRS server running elsewhere, you can upload this file using the Administration > Manage Modules page.

### IntelliJ IDEA project setup

1.  In the "Welcome" dialog, click **Import Project** and select the `openmrs/pom.xml` file inside your `buendia` repo.  As you proceed through the import wizard:
      * Turn on **Search for projects recursively** and **Import Maven projects automatically**.
      * On the "Select Maven projects to import" page, you only need the project named `org.projectbuendia:projectbuendia.openmrs`.  You can deselect the others to reduce clutter.

2.  After you click **Finish**, wait a few moments for IntelliJ IDEA to import the project.  The projectbuendia.openmrs module should appear in the Project pane on the left.

You're all set!

Most of the interesting code resides in [openmrs/omod/src/main/java/org/openmrs/projectbuendia/webservices.rest](http://github.com/projectbuendia/buendia/openmrs/omod/src/main/java/org/openmrs/projectbuendia/webservices.rest).  You can make changes in IntelliJ IDEA and use the **Build** command to confirm that the module builds correctly.

When you want to test your module, use `tools/openmrs_build` and `tools/openmrs_run` from a Terminal within IntelliJ IDEA or any command shell.  You can also do `tools/openmrs_build -DskipTests` to build without running tests (use with care).


### Debugging the server

If you start the OpenMRS server from the shell with `tools/openmrs_run`, it will run with remote debugging enabled so that you can debug the running server from within IntelliJ IDEA.  To set this up:

1. Click Run > Edit Configurations...

2. Click the little plus button (+) in the top-left corner and select **Remote**.

3. Change "Unnamed" to something recognizable, then click **OK**.

Now when you click Run > Debug and use this configuration, IntelliJ IDEA will connect to the currently running OpenMRS server.

### Debugging the Unit Tests

You can debug the unit tests with

```shell
cd openmrs
mvn -Dmaven.surefire.debug test
```

The tests will pause until a debugger has attached. See the [Surefire Documentation](http://maven.apache.org/surefire/maven-surefire-plugin/examples/debugging.html) for more information.
