package io.antarescircuit.jabbah.edit.properties

import io.antarescircuit.jabbah.edit.BeanProvider
import io.antarescircuit.jabbah.edit.componentBeanProvider
import javax.swing.filechooser.FileFilter

/** A file path property with an optional filter for its file chooser. */
class FilePathProperty(
    propertyName: String,
    baseKey: String,
    beanProvider: BeanProvider = componentBeanProvider,
    val fileFilter: FileFilter? = null,
) : CommandPropertySwing<FilePath>(propertyName, baseKey, FilePath::class.java, beanProvider)
