cmake_minimum_required(VERSION 3.22.1)
project("talkingclock")

add_library(
    talkingclock
    SHARED
    native-lib.cpp
)

find_library(
    log-lib
    log
)

target_link_libraries(
    talkingclock
    ${log-lib}
)
