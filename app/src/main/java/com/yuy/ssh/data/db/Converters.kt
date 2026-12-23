package com.yuy.ssh.data.db

import androidx.room.TypeConverter
import com.yuy.ssh.data.entity.AuthMethod
import com.yuy.ssh.data.entity.AuthType
import com.yuy.ssh.data.entity.ForwardType
import com.yuy.ssh.data.entity.ProxyType

class Converters {
    @TypeConverter fun authTypeToString(v: AuthType): String = v.name
    @TypeConverter fun stringToAuthType(v: String): AuthType = AuthType.valueOf(v)
    @TypeConverter fun proxyTypeToString(v: ProxyType): String = v.name
    @TypeConverter fun stringToProxyType(v: String): ProxyType = ProxyType.valueOf(v)
    @TypeConverter fun authMethodToString(v: AuthMethod): String = v.name
    @TypeConverter fun stringToAuthMethod(v: String): AuthMethod = AuthMethod.valueOf(v)
    @TypeConverter fun forwardTypeToString(v: ForwardType): String = v.name
    @TypeConverter fun stringToForwardType(v: String): ForwardType = ForwardType.valueOf(v)
}
