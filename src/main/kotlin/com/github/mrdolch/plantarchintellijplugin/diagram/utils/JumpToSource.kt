package com.github.mrdolch.plantarchintellijplugin.diagram.utils

import com.github.mrdolch.plantarchintellijplugin.I18n
import com.intellij.ide.util.PsiElementListCellRenderer
import com.intellij.navigation.NavigationItem
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.project.Project
import com.intellij.openapi.roots.ProjectFileIndex
import com.intellij.openapi.ui.popup.JBPopupFactory
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.pom.Navigatable
import com.intellij.psi.JavaPsiFacade
import com.intellij.psi.PsiElement
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.search.PsiShortNamesCache

object JumpToSource {
  fun jumpToClassInSources(project: Project, classNameOrFqn: String) {
    // PSI/index access must happen inside a read action.
    if ('.' in classNameOrFqn) {
      val cls =
          ReadAction.compute<PsiElement?, RuntimeException> {
            val scope = GlobalSearchScope.projectScope(project)
            JavaPsiFacade.getInstance(project)
                .findClass(classNameOrFqn, scope)
                ?.takeIf { elementIsInSources(project, it) }
          }
      if (cls != null) {
        navigateToElement(project, cls)
      } else {
        notifyNotFound(project, I18n.message("jump.to.source.not.in.sources", classNameOrFqn))
      }
      return
    }

    val candidates =
        ReadAction.compute<List<PsiElement>, RuntimeException> {
          val scope = GlobalSearchScope.projectScope(project)
          PsiShortNamesCache.getInstance(project)
              .getClassesByName(classNameOrFqn, scope)
              .filter { elementIsInSources(project, it) }
        }

    when (candidates.size) {
      0 -> notifyNotFound(project, I18n.message("jump.to.source.not.in.sources", classNameOrFqn))
      1 -> navigateToElement(project, candidates.first())
      else -> {
        val renderer =
            object : PsiElementListCellRenderer<PsiElement>() {
              override fun getElementText(element: PsiElement): String =
                  ReadAction.compute<String, RuntimeException> {
                    (element as? NavigationItem)?.presentation?.presentableText
                        ?: element.toString()
                  }

              override fun getContainerText(element: PsiElement, name: String): String? =
                  ReadAction.compute<String?, RuntimeException> {
                    (element as? NavigationItem)?.presentation?.locationString
                  }

              override fun getIconFlags(): Int = 0
            }

        runCatching {
          JBPopupFactory.getInstance()
              .createPopupChooserBuilder(candidates.toList())
              .setTitle(I18n.message("popup.jump.to.source.title", classNameOrFqn))
              .setRenderer(renderer)
              .setItemChosenCallback { navigateToElement(project, it) }
              .createPopup()
              .showInFocusCenter()
        }
      }
    }
  }

  private fun elementIsInSources(project: Project, element: PsiElement): Boolean {
    // IMMER über das navigationElement gehen (führt bei Kotlin zu .kt statt Light-Class)
    val vFile: VirtualFile? = element.navigationElement.containingFile?.virtualFile
    if (vFile == null) return false
    val index = ProjectFileIndex.getInstance(project)
    // Nur echte Source-Inhalte, keine Libraries/Decompiled/JAR
    return index.isInSourceContent(vFile) && !index.isInLibraryClasses(vFile)
  }

  private fun navigateToElement(project: Project, element: PsiElement) {
    val target =
        ReadAction.compute<NavigationTarget?, RuntimeException> {
          val nav = element.navigationElement
          val vFile = nav.containingFile?.virtualFile
          if (vFile != null) NavigationTarget.File(vFile, nav.textOffset)
          else (nav as? Navigatable)?.let { NavigationTarget.Element(it) }
        }
    when (target) {
      is NavigationTarget.File ->
          FileEditorManager.getInstance(project)
              .openTextEditor(OpenFileDescriptor(project, target.file, target.offset), true)
      is NavigationTarget.Element -> target.element.navigate(true)
      null -> {}
    }
  }

  private sealed interface NavigationTarget {
    data class File(val file: VirtualFile, val offset: Int) : NavigationTarget

    data class Element(val element: Navigatable) : NavigationTarget
  }

  private fun notifyNotFound(project: Project, name: String) {
    NotificationGroupManager.getInstance()
        .getNotificationGroup("PlantArch")
        .createNotification(
            I18n.message("notification.class.not.found.in.sources", name),
            NotificationType.WARNING,
        )
        .notify(project)
  }
}
