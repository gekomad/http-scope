#!/bin/bash
#

RED='\033[0;31m'
BLUE='\033[0;34m'
GREEN='\033[0;32m'
NC='\033[0m' # No Color
set -e
printf "${BLUE}\nIs your user able to run docker? (sudo usermod -aG docker $USER)${NC}\n\n"
printf "${BLUE}start-opensearch.sh...${NC}\n"
./start-opensearch.sh
if [[ $? != "0" ]]
then
  printf "${RED}error in start-opensearch.sh${NC}\n"
  exit 1
fi
printf "${BLUE}start-kafka.sh...${NC}\n"
./start-kafka.sh httpscope_IT_log
if [[ $? != "0" ]]
then
  printf "${RED}error in start-kafka.sh${NC}\n"
  exit 1
fi

printf "${BLUE}scalafix...${NC}\n"
sbt scalafix
printf "${BLUE}sbt -Dconf=it.conf test...${NC}\n"
sbt -Dconf=it.conf test
if [ $? -eq 0 ]; then
    res="${GREEN}TEST OK${NC}"
else
  res="${RED}TEST FAILED${NC}"
fi
docker_opensearch_image="ac2-local-opensearch"
printf "${BLUE}stop $dockeropensearch_image...${NC}\n"
docker rm -f $docker_opensearch_image 2>/dev/null
cd kafka
printf "${BLUE}stop kafka...${NC}\n"
docker compose down >/dev/null 2>/dev/null
cd ..
printf "${GREEN}dependencyUpdates...${NC}\n"
sbt dependencyUpdates
printf "$res\n"

exit 0
