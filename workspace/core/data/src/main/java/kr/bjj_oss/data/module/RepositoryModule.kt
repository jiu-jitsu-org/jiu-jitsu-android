package kr.bjj_oss.data.module

import kr.bjj_oss.data.repository.PublicProfileRepository
import kr.bjj_oss.data.repository.impl.PublicProfileRepositoryImpl
import kr.bjj_oss.data.repository.ProfileChanges
import android.content.Context
import kr.bjj_oss.data.repository.WebSessionRepository
import kr.bjj_oss.data.repository.impl.WebSessionRepositoryImpl
import com.squareup.moshi.Moshi
import kr.bjj_oss.data.api.BootStrapService
import kr.bjj_oss.data.api.CommunityService
import kr.bjj_oss.data.api.ImageKitService
import kr.bjj_oss.data.api.ImageService
import kr.bjj_oss.data.api.LoginService
import kr.bjj_oss.data.api.UserService
import kr.bjj_oss.data.repository.BootStrapRepository
import kr.bjj_oss.data.repository.CommunityRepository
import kr.bjj_oss.data.repository.ImageRepository
import kr.bjj_oss.data.repository.SessionRepository
import kr.bjj_oss.data.repository.SnsLoginRepository
import kr.bjj_oss.data.repository.UserRepository
import kr.bjj_oss.data.repository.impl.BootStrapInfoRepository
import kr.bjj_oss.data.repository.impl.CommunityRepositoryImpl
import kr.bjj_oss.data.repository.impl.ImageRepositoryImpl
import kr.bjj_oss.data.repository.impl.LoginUserRepositoryImpl
import kr.bjj_oss.data.repository.impl.SessionRepositoryImpl
import kr.bjj_oss.data.repository.impl.UserRepositoryImpl
import kr.bjj_oss.data.session.SessionLocalDataSource
import kr.bjj_oss.data.session.TokenRefreshCoordinator
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kr.bjj_oss.data.api.NoticeService
import kr.bjj_oss.data.repository.NoticeRepository
import kr.bjj_oss.data.repository.impl.NoticeRepositoryImpl
import javax.inject.Singleton
import kr.bjj_oss.data.push.PushRegistrationCoordinator

@Module
@InstallIn(SingletonComponent::class)
object RepositoryModule {
    @Provides
    @Singleton
    fun provideWebSessionRepository(store: SessionLocalDataSource, refresh: TokenRefreshCoordinator, moshi: Moshi): WebSessionRepository =
        WebSessionRepositoryImpl(store, refresh, moshi)


    @Provides
    @Singleton
    fun provideSnsLoginRepository(
        loginService: LoginService,
        session: SessionRepository,
    ): SnsLoginRepository = LoginUserRepositoryImpl(loginService, session)

    @Provides
    @Singleton
    fun provideBootStrapRepository(
        bootStrapService: BootStrapService,
        @ApplicationContext context: Context,
    ): BootStrapRepository = BootStrapInfoRepository(bootStrapService, context)

    @Provides
    @Singleton
    fun provideUserRepository(
        userService: UserService, changes: ProfileChanges,
        loginService: LoginService,
        session: SessionLocalDataSource,
        accounts: SessionRepository,
    ): UserRepository = UserRepositoryImpl(userService, loginService, session, changes, accounts)

    @Provides
    @Singleton
    fun provideCommunityRepository(
        communityService: CommunityService, changes: ProfileChanges,
        analytics: kr.bjj_oss.data.repository.AnalyticsRepository,
    ): CommunityRepository = CommunityRepositoryImpl(communityService, changes, analytics)

    @Provides
    fun providePublicProfileRepository(service: CommunityService, changes: ProfileChanges): PublicProfileRepository =
        PublicProfileRepositoryImpl(service, changes)

    @Provides
    @Singleton
    fun provideImageRepository(
        @ApplicationContext context: Context,
        imageService: ImageService,
        imageKitService: ImageKitService,
        userService: UserService,
        changes: ProfileChanges,
    ): ImageRepository = ImageRepositoryImpl(context, imageService, imageKitService, userService, changes)

    @Provides
    @Singleton
    internal fun provideSessionRepository(
        localDataSource: SessionLocalDataSource,
        refreshCoordinator: TokenRefreshCoordinator,
        communityRepository: CommunityRepository,
        push: PushRegistrationCoordinator,
        notices: NoticeRepository,
        users: UserService,
        analytics: kr.bjj_oss.data.repository.AnalyticsRepository,
    ): SessionRepository = SessionRepositoryImpl(localDataSource, refreshCoordinator, communityRepository, push, notices, users, analytics)

    @Provides
    @Singleton
    fun provideNoticeReository(
        noticeService: NoticeService,
        localDataSource: SessionLocalDataSource,
    ): NoticeRepository = NoticeRepositoryImpl(noticeService, localDataSource)

}
