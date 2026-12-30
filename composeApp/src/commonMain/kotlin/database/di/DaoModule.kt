package database.di

import database.AppDatabase
import database.dao.ContentEntityDao
import database.dao.LibraryDao
import database.dao.ListEntityDao
import database.dao.PersonalRatingDao
import org.koin.dsl.module

val daoModule = module {
    single { provideContentEntityDao(get()) }
    single { provideListEntityDao(get()) }
    single { providePersonalRatingDao(get()) }
    single<LibraryDao> { get<AppDatabase>().libraryDao() }
}

private fun provideContentEntityDao(appDatabase: AppDatabase): ContentEntityDao = appDatabase.contentEntityDao()

private fun provideListEntityDao(appDatabase: AppDatabase): ListEntityDao = appDatabase.listEntityDao()

private fun providePersonalRatingDao(appDatabase: AppDatabase): PersonalRatingDao = appDatabase.personalRatingDao()
