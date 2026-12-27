package dev.mutwakil.androidide.computervision.di

import android.content.Context
import dev.mutwakil.androidide.computervision.data.repository.DrawableImportHelper
import dev.mutwakil.androidide.computervision.data.repository.VisionRepository
import dev.mutwakil.androidide.computervision.data.repository.VisionRepositoryImpl
import dev.mutwakil.androidide.computervision.data.source.OcrSource
import dev.mutwakil.androidide.computervision.data.source.YoloModelSource
import dev.mutwakil.androidide.computervision.domain.GenericBoxResolver
import dev.mutwakil.androidide.computervision.domain.RegionOcrProcessor
import dev.mutwakil.androidide.computervision.domain.usecase.GenerateXmlUC
import dev.mutwakil.androidide.computervision.domain.usecase.ImportPlaceholderImageUC
import dev.mutwakil.androidide.computervision.domain.usecase.PrepareImageUC
import dev.mutwakil.androidide.computervision.domain.usecase.RemovePlaceholderImageUC
import dev.mutwakil.androidide.computervision.domain.usecase.RunVisionUC
import dev.mutwakil.androidide.computervision.ui.viewmodel.ComputerVisionViewModel
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.core.scope.Scope
import org.koin.dsl.module

fun computerVisionModule(contextProvider: Scope.() -> Context) = module {

    single { YoloModelSource() }
    single { OcrSource(contextProvider()) }
    single { RegionOcrProcessor(ocrSource = get()) }
    single { GenericBoxResolver() }

    single<VisionRepository> {
        val context = contextProvider()
        VisionRepositoryImpl(
            assetManager = context.assets,
            yoloModelSource = get(),
            ocrSource = get()
        )
    }

    single { DrawableImportHelper(contentResolver = contextProvider().contentResolver) }
    single { GenerateXmlUC() }
    single { ImportPlaceholderImageUC(drawableImportHelper = get()) }
    single { PrepareImageUC(contentResolver = contextProvider().contentResolver) }
    single { RemovePlaceholderImageUC(drawableImportHelper = get()) }
    single { RunVisionUC(repository = get(), boxResolver = get(), regionOcrProcessor = get()) }

    viewModel { (layoutFilePath: String?, layoutFileName: String?) ->
        ComputerVisionViewModel(
            repository = get(),
            prepareImageUC = get(),
            runVisionUC = get(),
            generateXmlUC = get(),
            importPlaceholderImageUC = get(),
            removePlaceholderImageUC = get(),
            layoutFilePath = layoutFilePath,
            layoutFileName = layoutFileName
        )
    }
}
