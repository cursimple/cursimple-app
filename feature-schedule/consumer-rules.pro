# The read-only Word preview does not use the desktop metafile geometry accessors.
-dontwarn java.awt.Dimension
-dontwarn java.awt.Rectangle

# Log4j uses standard service loading on Android. Its OSGi integration is optional.
-dontwarn aQute.bnd.annotation.spi.ServiceConsumer
-dontwarn aQute.bnd.annotation.spi.ServiceProvider
-dontwarn org.osgi.framework.**
