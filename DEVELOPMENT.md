# Developing RCPTT in Eclipse

This setup was tested on macOS arm64 with Eclipse IDE for Eclipse Committers 4.42,
its bundled Java 25 runtime, and JDK 21 for the projects. The IDE runtime and
the JDK used to build projects are separate settings.

## Prepare the host IDE

1. Clone the repository and install JDK 21 and Eclipse IDE for Eclipse Committers.
2. Open **Help > Install New Software**. Enter the following update site in **Work with**:

   `https://download.eclipse.org/tools/aspectj/ajdt/439/dev/update/`

   Select **AspectJ Development Tools** (AJDT 2.3.0), finish the installation and restart Eclipse.
   The target platform provides the AspectJ runtime. The host IDE needs AJDT to compile the aspects.
   If p2 reports a conflict with XRef 2.2.4, update XRef, AspectJ Compiler and Equinox Weaving SDK
   from the same site before installing AJDT.
3. In **Preferences > Java > Installed JREs**, add JDK 21.
   Under **Execution Environments**, select JDK 21 for JavaSE-21.
   If the build reports `Failed to init ct.sym` for `JavaAppletPlugin`, check the older environments too.
   We used JDK 21 for JavaSE-1.6, JavaSE-1.7, JavaSE-1.8 and JavaSE-17.
4. In **Preferences > Java > Compiler**, set the workspace compliance level to **21**.
   With compliance 25, AJDT generated Java 25 classes (version 69) even for projects configured for Java 17.
   The Java 21 launch configurations can load classes up to version 65.

## Import and build the desktop projects

1. Select **File > Import > General > Existing Projects into Workspace** and choose the checkout root.
   Enable **Search for nested projects** and leave **Copy projects into workspace** unchecked.
2. Include `development` and `org.eclipse.rcptt.targets`. Skip `modules/rap` for desktop development.
   On macOS, exclude or close the Windows fragment `org.eclipse.rcptt.core.swt.win64`.
3. Open [latest/ide.target](releng/target-platforms/latest/ide.target) in `org.eclipse.rcptt.targets`.
   Wait for the repositories to resolve and click **Set as Active Target Platform**.
4. Run **Project > Clean** and rebuild the workspace. Check the **Problems** view for errors.
   Repeat this step after changing compiler compliance to replace previously compiled aspects.

## Run and connect

In the host IDE, open **Run > Debug Configurations > Eclipse Application**.
The [shared launch configurations](devenv/launches) appear under `development/launches` in the workspace.

1. Start **RCPTT IDE AUT**. This launches an Eclipse application under test (AUT) with the RCPTT runtime.
2. Check the latest session in `${workspace_loc}/../runtime-RCPTTIDEAUT/.metadata/.log`.
   Here `${workspace_loc}` is the host workspace directory.
   Look for `ECL server started on port` and `Tesla server started on port`.
3. Start **RCPTT IDE** from the host IDE. This launches the RCPTT workbench that controls the AUT.
4. In the RCPTT workbench, open **Run Configurations** and create a **Remote Application Under Test (RCPTT)**.
   Set **Host** to `localhost`, enter the **ECL port** and **Tesla port** from step 2, then click **Run**.

The AUT requests ECL port `5379` and Tesla port `7927`.
Both `org.eclipse.rcptt.ecl.server.tcp.ui` and `org.eclipse.rcptt.runtime.ui` can start ECL in the same JVM.
If the first plug-in takes `5379`, the runtime searches for a free port starting at `7001`.
For example, our runtime reported ECL `7001` and Tesla `7927`. Use the ports reported for your session.

## Check launch dependencies

Use **Plug-ins > Validate Plug-ins** in each launch configuration to check for unresolved requirements.
Both configurations resolved locally even though the saved selections included an unavailable `com.jcraft.jsch`.
The AUT also listed four `com.xored.q7.quality.mockups.*` bundles.
For tests using the **Q7 Quality Mockups** view, import those projects from
[xored/q7.quality.mockups](https://github.com/xored/q7.quality.mockups).

Maven/Tycho builds use the Maven repository declarations, not the active PDE target.
See [CONTRIBUTING.md](CONTRIBUTING.md) for the Maven build and contribution rules.
