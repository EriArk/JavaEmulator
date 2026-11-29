cmake_minimum_required(VERSION 3.22)
project(abyssplaydate C)
add_library(abyssplaydate SHARED bridge.c)
target_link_libraries(abyssplaydate dl)
