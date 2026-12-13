cmake_minimum_required(VERSION 3.22.1)
project("gbclassic")

add_library(gbclassic SHARED native-lib.cpp)

target_link_libraries(gbclassic log)
