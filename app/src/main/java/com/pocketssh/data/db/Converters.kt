package com.pocketssh.data.db

import androidx.room.TypeConverter
import com.pocketssh.data.entity.AuthType
import com.pocketssh.data.entity.ProxyType

class Converters {
    @TypeConverter fun authTypeToString(v: AuthType): String = v.name
    @TypeConverter fun stringToAuthType(v: String): AuthType = AuthType.valueOf(v)
    @TypeConverter fun proxyTypeToString(v: ProxyType): String = v.name
    @TypeConverter fun stringToProxyType(v: String): ProxyType = ProxyType.valueOf(v)
}
